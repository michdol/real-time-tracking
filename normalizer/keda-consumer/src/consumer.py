import boto3
from typing import Any, Protocol, Callable

from event_schemas.event_pb2 import EventEnvelope

from normalizers.fluent_float.normalizer import FluentFloatNormalizer
from normalizers.dynamodb.client import DynamoDBClient


class Normalizer(Protocol):
    def normalize(self, raw_event: dict) -> list[EventEnvelope]: ...


def build_fluent_float_normalizer(dynamodb: DynamoDBClient) -> FluentFloatNormalizer:
    return FluentFloatNormalizer(dynamodb)


NORMALIZER_CLASSES: dict[str, Callable] = {
    "FluentFloat": build_fluent_float_normalizer,
}


def consume(raw_event: dict[str, Any], provider: str):
    builder_function = get_normalizer(provider)
    # FIXME: settings from env vars
    boto3_client = boto3.resource("dynamodb", region_name="eu-central-1")
    dynamodb = DynamoDBClient(
        table_name="fluent-flow-entities", boto3_client=boto3_client
    )
    normalizer = builder_function(dynamodb)
    dcsa_events: list[EventEnvelope] = normalizer.normalize(raw_event)
    print("normalized events", dcsa_events)


def get_normalizer(provider: str) -> Callable:
    try:
        return NORMALIZER_CLASSES[provider]
    except KeyError:
        raise Exception("Consumer: I'm angry")
