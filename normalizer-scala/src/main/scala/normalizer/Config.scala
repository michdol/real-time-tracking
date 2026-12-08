package normalizer

import cats.effect.IO

final case class AppConfig(
  bootstrapServers: String,
  schemaRegistryUrl: String,
  rawTopic: String,
  normalizedTopic: String,
  dlqTopic: String,
  consumerGroup: String,
  saslUsername: Option[String],
  saslPassword: Option[String],
  instanceId: String
)

object AppConfig:
  def load: IO[AppConfig] = IO {
    def env(key: String, default: => String): String =
      sys.env.getOrElse(key, default)

    AppConfig(
      bootstrapServers  = env("KAFKA_BOOTSTRAP_SERVERS", "redpanda-0:9092"),
      schemaRegistryUrl = env("SCHEMA_REGISTRY_URL", "http://redpanda-0:8081"),
      rawTopic          = env("KAFKA_RAW_EVENTS_TOPIC", "raw-events"),
      normalizedTopic   = env("KAFKA_NORMALIZED_EVENTS_TOPIC", "normalized-events"),
      dlqTopic          = env("KAFKA_GROUP", "raw-events-dlq"),
      consumerGroup     = env("CONSUMER_GROUP", "normalizer-scala-group"),
      saslUsername      = sys.env.get("KAFKA_SASL_USERNAME"),
      saslPassword      = sys.env.get("KAFKA_SASL_PASSWORD"),
      instanceId        = env("HOSTNAME", "normalizer-local")
    )
  }
