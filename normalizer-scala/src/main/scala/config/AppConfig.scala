package config

import cats.effect.IO


final case class KafkaConfig(
    bootstrapServers: String,
    group: String,
    saslUsername: String,
    saslPassword: String,
    rawEventsTopic: String,
    rawDlqTopic: String,
    normalizedEventsTopic: String
)


object KafkaConfig {
  def load: IO[KafkaConfig] = IO.delay {
    KafkaConfig(
      bootstrapServers =
        sys.env.getOrElse("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092"),
      group = sys.env.getOrElse("KAFKA_GROUP", "local-ff-normalizer"),
      saslUsername =
        sys.env.getOrElse("KAFKA_RAW_EVENTS_DQL", "fluentfloat.dlq"),
      saslPassword =
        sys.env.getOrElse("KAFKA_RAW_EVENTS_DQL", "fluentfloat.dlq"),
      rawEventsTopic =
        sys.env.getOrElse("KAFKA_RAW_EVENTS_TOPIC", "local.ff.raw"),
      rawDlqTopic =
        sys.env.getOrElse("KAFKA_RAW_EVENTS_DQL", "fluentfloat.dlq"),
      normalizedEventsTopic =
        sys.env.getOrElse("KAFKA_NORMALIZED_EVENTS_TOPIC", "local.dcsa.events")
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
      tableName =
        sys.env.getOrElse("DYNAMODB_TABLE_NAME", "local-dynamodb-table-name"),
      ttlSeconds = sys.env
        .get("FLUENT_FLOAT_TTL_SECONDS")
        .flatMap(_.toLongOption)
        .getOrElse(86400L),
      region = sys.env.getOrElse("DYNAMODB_REGION", "us-east-1"),
      endpoint = sys.env.get("DYNAMODB_URL").filter(_.nonEmpty)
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
