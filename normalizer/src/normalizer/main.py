import logging
import json
import sys

from confluent_kafka import Consumer
from pathlib import Path
from settings import settings
from consumer import consume

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s",
    stream=sys.stdout,
)
logger = logging.getLogger(__name__)


def main():
    consumer = Consumer(settings.kafka.consumer_config)
    consumer.subscribe([settings.kafka.raw_events_topic])
    while True:
        message = consumer.poll(1.0)
        # TODO: handle this
        if message is None or message.error():
            continue
        consume(json.loads(message.value()), message.key().decode("utf-8"))

        HEALTH_FILE.touch(exist_ok=True)


if __name__ == "__main__":
    logger.info("Starting normalizer process")
    HEALTH_FILE = Path("/tmp/healthy")
    HEALTH_FILE.touch(exist_ok=True)
    try:
        main()
    except KeyboardInterrupt:
        pass
    finally:
        HEALTH_FILE.unlink(missing_ok=True)
    logger.info("Exitting normalizer process")
