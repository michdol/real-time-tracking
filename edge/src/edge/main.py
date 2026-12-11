import asyncio
from typing import Annotated
from contextlib import asynccontextmanager
from fastapi import FastAPI, Request, Depends, HTTPException
from confluent_kafka.aio import AIOProducer

from edge.settings import settings
from edge.dependencies.auth import get_current_provider


@asynccontextmanager
async def lifespan(app: FastAPI):
    producer = AIOProducer(settings.kafka.producer_config)
    setattr(app, "producer", producer)
    yield
    try:
        await producer.flush()
    finally:
        await producer.close()


app = FastAPI(lifespan=lifespan)


@app.get("/health/live")
async def health_live():
    return "OK"


@app.get("/health/ready")
async def health_ready():
    try:
        metadata = await app.producer.list_topics(timeout=1.0)
        if not metadata.brokers:
            raise HTTPException(status_code=503, detail="No kafka brokers available")
        return "OK"
    except Exception as e:
        raise HTTPException(status_code=503, detail=f"Something went wrong {e}")


@app.post("/event")
async def events(
    request: Request,  # provider_id: Annotated[str, Depends(get_current_provider)],
) -> dict:
    """
    Send events to Kafka immediately.
    """
    provider_id = "FluentFloat"
    await request.app.producer.produce(
        settings.kafka.raw_events_topic,
        key=provider_id,
        value=await request.body(),
        # headers=[("provider", provider_id.encode("utf-8"))],
    )
    await request.app.producer.flush()
    return {"status": "queued"}
