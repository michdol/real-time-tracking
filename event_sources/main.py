import argparse
import asyncio
import copy
import json
import random
import signal
import time
import uuid
from datetime import datetime, timedelta, timezone
from pathlib import Path
import httpx

EDGE_URL = "http://localhost:8000/event"
EVENTS_FILE = Path("events.json")

# Weighted mix for real-world traffic (~60% happy path, ~40% edge cases/chaos)
SCENARIO_WEIGHTS: list[tuple[str, int]] = [
    ("happy_path", 60),
    ("duplicates", 10),
    ("missing_events", 8),
    ("out_of_order", 7),
    ("eta_churn", 6),
    ("poison_pill_batch", 3),
    ("broken_payload", 3),
    ("race_duplicate", 3),
]


def load_templates(path: Path) -> list[dict]:
    data = json.loads(path.read_text(encoding="utf-8"))
    return data["events"] if isinstance(data, dict) else data


def pick_scenario() -> str:
    names, weights = zip(*SCENARIO_WEIGHTS)
    return random.choices(names, weights=weights, k=1)[0]


def make_ship_events(templates: list[dict], ship_num: int) -> list[dict]:
    tag = f"s{ship_num}_{uuid.uuid4().hex[:6]}"
    base_time = datetime.now(timezone.utc) - timedelta(hours=25)
    events = []
    for idx, tpl in enumerate(templates):
        evt = copy.deepcopy(tpl)
        evt["id"] = f"{evt['id']}_{tag}"
        evt["time"] = (base_time + timedelta(hours=idx)).strftime(
            "%Y-%m-%dT%H:%M:%S.000Z"
        )
        for rel in evt.get("relationships", []):
            rel["objectId"] = f"{rel['objectId']}_{tag}"
        events.append(evt)
    return events


async def post_raw(client: httpx.AsyncClient, body: str, stats: dict, label: str):
    try:
        resp = await client.post(
            EDGE_URL, content=body, headers={"Content-Type": "application/json"}
        )
        stats["http"][resp.status_code] = stats["http"].get(resp.status_code, 0) + 1
        stats["scenarios"][label] = stats["scenarios"].get(label, 0) + 1
    except Exception as exc:
        stats["errors"] += 1
        if stats["errors"] <= 10:
            print(f"[{label}] Network error: {exc}")


async def post_batch(
    client: httpx.AsyncClient, events: list[dict], stats: dict, label: str
):
    await post_raw(client, json.dumps({"events": events}), stats, label)


async def run_ship(
    client: httpx.AsyncClient,
    templates: list[dict],
    ship_num: int,
    scenario: str,
    stats: dict,
    delay_sec: float,
    stop_event: asyncio.Event,
):
    events = make_ship_events(templates, ship_num)

    if scenario == "happy_path":
        for evt in events:
            if stop_event.is_set():
                return
            await post_batch(client, [evt], stats, scenario)
            if delay_sec > 0:
                await asyncio.sleep(delay_sec * random.uniform(0.5, 1.5))

    elif scenario == "duplicates":
        for batch in (events[:12], events[6:18], events[18:]):
            if stop_event.is_set():
                return
            await post_batch(client, batch, stats, scenario)
            if delay_sec > 0:
                await asyncio.sleep(delay_sec)

    elif scenario == "missing_events":
        partial = [e for e in events if random.random() < 0.6][:12]
        for evt in partial:
            if stop_event.is_set():
                return
            await post_batch(client, [evt], stats, scenario)
            if delay_sec > 0:
                await asyncio.sleep(delay_sec)

    elif scenario == "out_of_order":
        for evt in random.sample(events, len(events)):
            if stop_event.is_set():
                return
            await post_batch(client, [evt], stats, scenario)
            if delay_sec > 0:
                await asyncio.sleep(delay_sec)

    elif scenario == "eta_churn":
        eta_tpl = events[min(15, len(events) - 1)]
        for rev in range(10):
            if stop_event.is_set():
                return
            evt = copy.deepcopy(eta_tpl)
            evt["id"] = f"{evt['id']}_rev{rev}"
            await post_batch(client, [evt], stats, scenario)

    elif scenario == "poison_pill_batch":
        bad_evt = copy.deepcopy(events[0])
        bad_evt["time"] = "NOT-A-VALID-TIMESTAMP"
        await post_batch(
            client, [events[0], events[1], bad_evt, events[2]], stats, scenario
        )

    elif scenario == "broken_payload":
        await post_raw(client, '{"events": [BROKEN_JSON', stats, scenario)
        unknown_evt = copy.deepcopy(events[0])
        unknown_evt["type"] = "Unknown Alien Event"
        await post_batch(client, [unknown_evt], stats, scenario)

    elif scenario == "race_duplicate":
        target = events[0]
        await asyncio.gather(
            *(post_batch(client, [target], stats, scenario) for _ in range(10))
        )


async def reporter(stats: dict, stop_event: asyncio.Event, interval: float = 5.0):
    """Prints live throughput and error counters every few seconds."""
    last_reqs = 0
    last_time = time.perf_counter()
    while not stop_event.is_set():
        await asyncio.sleep(interval)
        now = time.perf_counter()
        total_reqs = sum(stats["http"].values())
        rps = (total_reqs - last_reqs) / (now - last_time)
        last_reqs, last_time = total_reqs, now
        print(
            f"[LIVE] {rps:6.1f} req/s | ships_done={stats['ships_completed']} "
            f"| http={stats['http']} | net_errors={stats['errors']}"
        )


async def run_real_world(templates: list[dict], concurrency: int, delay_sec: float):
    stop_event = asyncio.Event()
    loop = asyncio.get_running_loop()
    for sig in (signal.SIGINT, signal.SIGTERM):
        loop.add_signal_handler(sig, stop_event.set)

    stats = {"http": {}, "scenarios": {}, "errors": 0, "ships_completed": 0}
    ship_counter = 0
    limits = httpx.Limits(
        max_connections=concurrency * 2, max_keepalive_connections=concurrency
    )

    async def ship_worker(worker_id: int, client: httpx.AsyncClient):
        nonlocal ship_counter
        # Stagger startup slightly so all ships don't fire on the exact same millisecond
        await asyncio.sleep(random.uniform(0, 0.5))
        while not stop_event.is_set():
            ship_counter += 1
            ship_num = ship_counter
            scenario = pick_scenario()
            await run_ship(
                client, templates, ship_num, scenario, stats, delay_sec, stop_event
            )
            if not stop_event.is_set():
                stats["ships_completed"] += 1

    print(
        f"Starting REAL-WORLD infinite simulation ({concurrency} concurrent ships). Press Ctrl+C to stop."
    )
    start = time.perf_counter()
    async with httpx.AsyncClient(limits=limits, timeout=10.0) as client:
        rep_task = asyncio.create_task(reporter(stats, stop_event))
        workers = [
            asyncio.create_task(ship_worker(i, client)) for i in range(concurrency)
        ]
        await asyncio.gather(*workers)
        rep_task.cancel()

    elapsed = time.perf_counter() - start
    total_reqs = sum(stats["http"].values())
    print(
        f"\nStopped after {elapsed:.1f}s | Total ships={stats['ships_completed']} | Total reqs={total_reqs} ({total_reqs / max(elapsed, 0.01):.1f} req/s)"
    )
    print("HTTP status codes:", stats["http"])
    print("Requests by scenario:", stats["scenarios"])


async def run_batch(
    templates: list[dict], total_ships: int, concurrency: int, delay_sec: float
):
    stop_event = asyncio.Event()
    sem = asyncio.Semaphore(concurrency)
    stats = {"http": {}, "scenarios": {}, "errors": 0, "ships_completed": 0}
    scenario_names = [name for name, _ in SCENARIO_WEIGHTS]
    limits = httpx.Limits(
        max_connections=concurrency * 2, max_keepalive_connections=concurrency
    )

    async def bounded_ship(ship_num: int, client: httpx.AsyncClient):
        scenario = scenario_names[ship_num % len(scenario_names)]
        async with sem:
            await run_ship(
                client, templates, ship_num, scenario, stats, delay_sec, stop_event
            )
            stats["ships_completed"] += 1

    start = time.perf_counter()
    async with httpx.AsyncClient(limits=limits, timeout=10.0) as client:
        await asyncio.gather(*(bounded_ship(i, client) for i in range(total_ships)))

    elapsed = time.perf_counter() - start
    total_reqs = sum(stats["http"].values())
    print(
        f"\nFinished {total_ships} ships ({total_reqs} HTTP requests) in {elapsed:.2f}s ({total_reqs / elapsed:.1f} req/s)"
    )
    print("HTTP status codes:", stats["http"])
    print("Requests by scenario:", stats["scenarios"])


def main():
    parser = argparse.ArgumentParser(
        description="Multi-ship FluentFloat traffic & chaos simulator"
    )
    parser.add_argument("--mode", choices=["real-world", "batch"], default="real-world")
    parser.add_argument(
        "--concurrency", type=int, default=25, help="Concurrent active ships"
    )
    parser.add_argument(
        "--ships", type=int, default=40, help="Total ships (batch mode only)"
    )
    parser.add_argument(
        "--delay",
        type=float,
        default=0.05,
        help="Seconds between events per ship (0 = max burst)",
    )
    parser.add_argument("--url", default=EDGE_URL, help="Edge API endpoint URL")
    args = parser.parse_args()

    global EDGE_URL
    EDGE_URL = args.url
    templates = load_templates(EVENTS_FILE)

    if args.mode == "real-world":
        asyncio.run(run_real_world(templates, args.concurrency, args.delay))
    else:
        asyncio.run(run_batch(templates, args.ships, args.concurrency, args.delay))


if __name__ == "__main__":
    main()


"""
# 1. Infinite real-world stream (25 concurrent ships, all scenarios running continuously)
uv run python simulate_ships.py --mode real-world --concurrency 25 --delay 0.05

# 2. Maximum stress blast (100 concurrent ships, zero delay between events)
uv run python simulate_ships.py --mode real-world --concurrency 100 --delay 0

# 3. Fixed batch run (40 ships across all 8 scenarios, then exit)
uv run python simulate_ships.py --mode batch --ships 40
"""
