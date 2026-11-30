from typing import Any, Protocol

from event_schemas.event_pb2 import EventEnvelope

from src.normalizers.fluent_float.normalizer import FluentFloatNormalizer


class Normalizer(Protocol):
    def normalize(self, raw_event: dict) -> list[EventEnvelope]: ...


NORMALIZER_CLASSES: dict[str, type[Normalizer]] = {
    "FluentFloat": FluentFloatNormalizer,
}


def consume(raw_event: dict[str, Any]):
    provider = raw_event["provider"]
    normalizer_class = get_normalizer(provider)
    dcsa_events: list[EventEnvelope] = normalizer_class().normalize(raw_event)
    print(dcsa_events)


def get_normalizer(provider: str) -> type[Normalizer]:
    try:
        return NORMALIZER_CLASSES[provider]
    except KeyError:
        raise Exception("Consumer: I'm angry")
