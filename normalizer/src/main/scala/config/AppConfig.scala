package config

import cats.effect.IO


final case class KafkaConfig(
    bootstrapServers: String,
    group: String,
    saslUsername: String,
    saslPassword: String,
    rawEventsTopic: String,
    rawDlqTopic: String,
    normalizedEventsTopic: String,
    schemaRegistryUrl: Option[String]
) {
  def saslProperties: Map[String, String] =
    if (saslUsername.isEmpty) Map.empty
    else
      Map(
        "security.protocol" -> "SASL_PLAINTEXT",
        "sasl.mechanism" -> "SCRAM-SHA-256",
        "sasl.jaas.config" -> s"""org.apache.kafka.common.security.scram.ScramLoginModule required username="$saslUsername" password="$saslPassword";"""
      )
}


object KafkaConfig {
  def load: IO[KafkaConfig] = IO.delay {
    KafkaConfig(
      bootstrapServers =
        sys.env.getOrElse("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092"),
      group = sys.env.getOrElse("KAFKA_GROUP", "local-ff-normalizer"),
      saslUsername = sys.env.getOrElse("KAFKA_SASL_USERNAME", "test"),
      saslPassword = sys.env.getOrElse("KAFKA_SASL_PASSWORD", "test"),
      rawEventsTopic =
        sys.env.getOrElse("KAFKA_RAW_EVENTS_TOPIC", "local.ff.raw"),
      rawDlqTopic =
        sys.env.getOrElse("KAFKA_RAW_EVENTS_DQL_TOPIC", "local.ff.raw.dlq"),
      normalizedEventsTopic = sys.env.getOrElse(
        "KAFKA_NORMALIZED_EVENTS_TOPIC",
        "local.dcsa.events"
      ),
      schemaRegistryUrl = sys.env.get("SCHEMA_REGISTRY_URL").filter(_.nonEmpty)
    )
  }
}


final case class DynamoDBConfig(
    tableName: String,
    ttlSeconds: Long,
    region: String,
    endpoint: Option[String]
)


object DynamoDBConfig {
  def load: IO[DynamoDBConfig] = IO.delay {
    DynamoDBConfig(
      tableName = sys.env
        .getOrElse("FLUENT_FLOAT_DYNAMODB_TABLE", "local-dynamodb-table-name"),
      ttlSeconds = sys.env
        .get("FLUENT_FLOAT_TTL_SECONDS")
        .flatMap(_.toLongOption)
        .getOrElse(86400L),
      region = sys.env.getOrElse("AWS_REGION", "us-east-1"),
      endpoint = sys.env.get("AWS_ENDPOINT_URL").filter(_.nonEmpty)
    )
  }
}


final case class AppConfig(
    kafka: KafkaConfig,
    dynamodb: DynamoDBConfig
)


object AppConfig {
  def load: IO[AppConfig] =
    for {
      kafka <- KafkaConfig.load
      dynamodb <- DynamoDBConfig.load
    } yield AppConfig(kafka = kafka, dynamodb = dynamodb)
}
