package kafka

import cats.effect.{IO, Resource}
import config.KafkaConfig
import dcsa.tracking.v1.event.*
import scala.concurrent.duration.*
import fs2.kafka.*
import java.time.Instant
import java.nio.charset.StandardCharsets
import normalizer.NormalizationError
import io.confluent.kafka.schemaregistry.client.{
  CachedSchemaRegistryClient,
  SchemaRegistryClient
}
import io.confluent.kafka.schemaregistry.protobuf.ProtobufSchema
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger


class Fs2KafkaEventProducer(
    producer: KafkaProducer[IO, String, Array[Byte]],
    normalizedEventsTopic: String,
    dlqTopic: String,
    schemaId: Option[Int],
    logger: Logger[IO]
) extends EventProducer {

  override def publishNormalized(envelope: EventEnvelope): IO[Unit] =
    val key = partitionKey(envelope)
    val value = schemaId match {
      case Some(id) =>
        Fs2KafkaEventProducer.encodeWithSchemaId(id, envelope)
      case None => envelope.toByteArray
    }
    val record = ProducerRecord(
      topic = normalizedEventsTopic,
      key = key,
      value = value
    )

    producer.produce(ProducerRecords.one(record)).flatten.void

  private def partitionKey(envelope: EventEnvelope): String =
    envelope.payload match {

      case EventEnvelope.Payload.ShipmentEvent(shipment) =>
        shipment.documentId.getOrElse(envelope.eventId)

      case EventEnvelope.Payload.EquipmentEvent(equipment) =>
        equipment.documentReferences.headOption
          .map(_.documentValue)
          .orElse(Some(equipment.equipmentReference))
          .getOrElse(envelope.eventId)

      case EventEnvelope.Payload.TransportEvent(transport) =>
        transport.documentReferences.headOption
          .map(_.documentValue)
          .orElse(transport.references.headOption.map(_.referenceValue))
          .getOrElse(envelope.eventId)

      case EventEnvelope.Payload.Empty =>
        envelope.eventId
    }

  override def publishDlq(
      rawPayload: String,
      error: NormalizationError,
      key: String,
      sourceTopic: String,
      sourcePartition: Int,
      sourceOffset: Long
  ): IO[Unit] =
    val safePayload =
      Option(rawPayload).getOrElse("[debug] likely problem with payload")
    val safeKey = Option(key).getOrElse("[debug] likely problem with key")
    val dlqHeaders = Headers(
      Header("error-type", error.getClass.getSimpleName),
      Header("error-message", error.message),
      Header("message-key", safeKey),
      Header("source-topic", sourceTopic),
      Header("source-partition", sourcePartition.toString),
      Header("source-offset", sourceOffset.toString),
      Header("failed-at", Instant.now().toString)
    )
    val record = ProducerRecord(
      topic = dlqTopic,
      key = safeKey,
      value = safePayload.getBytes(StandardCharsets.UTF_8)
    ).withHeaders(dlqHeaders)

    logger.warn(
      s"dlq_routed provider=$safeKey topic=$sourceTopic partition=$sourcePartition " +
        s"offset=$sourceOffset errorType=${error.getClass.getSimpleName} " +
        s"errorMessage=${error.message}"
    ) *>
      producer.produce(ProducerRecords.one(record)).flatten.void
}


object Fs2KafkaEventProducer {
  def resource(config: KafkaConfig): Resource[IO, EventProducer] = {
    val settings = ProducerSettings[IO, String, Array[Byte]]
      .withBootstrapServers(config.bootstrapServers)
      .withAcks(Acks.All)
      .withEnableIdempotence(true)
      .withProperties(config.saslProperties)
      .withLinger(10.millis)
      .withBatchSize(65536)

    val logger: Logger[IO] =
      Slf4jLogger.getLoggerFromClass[IO](classOf[Fs2KafkaEventProducer])
    for {
      schemaId <- Resource.eval(
        config.schemaRegistryUrl match {
          case Some(url) =>
            registerSchema(url, config.normalizedEventsTopic, logger)
              .map(Some(_))
          case None => IO.pure(None)
        }
      )
      producer <- KafkaProducer.resource(settings)
    } yield new Fs2KafkaEventProducer(
      producer = producer,
      normalizedEventsTopic = config.normalizedEventsTopic,
      dlqTopic = config.rawDlqTopic,
      schemaId = schemaId,
      logger = logger
    )
  }

  private def registerSchema(
      schemaRegistryUrl: String,
      topic: String,
      logger: Logger[IO]
  ): IO[Int] =
    val subject = s"$topic-value"
    for {
      id <- IO.blocking {
        val client: SchemaRegistryClient =
          new CachedSchemaRegistryClient(schemaRegistryUrl, 100)
        val schema = new ProtobufSchema(EventEnvelope.javaDescriptor)

        client.register(subject, schema)
      }
      _ <- logger.info(
        s"Registered Protobuf schema for subject='$subject' with schemaId=$id"
      )
    } yield id

  private def encodeWithSchemaId(
      schemaId: Int,
      envelope: EventEnvelope
  ): Array[Byte] = {
    val payload = envelope.toByteArray
    val out = new ByteArrayOutputStream(6 + payload.length)
    // Magic byte (0x00)
    out.write(0)
    // 4-byte Schema ID
    out.write(ByteBuffer.allocate(4).putInt(schemaId).array())
    // Message index array: single byte 0x00 for top-level message
    out.write(0)
    // Raw ScalaPB Protobuf bytes
    out.write(payload)

    out.toByteArray
  }
}
