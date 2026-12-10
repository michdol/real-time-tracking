package kafka

import cats.effect.{IO, Resource}
import config.KafkaConfig
import dcsa.tracking.v1.event.*
import fs2.kafka.*
import java.nio.charset.StandardCharsets
import normalizer.NormalizationError


class Fs2KafkaEventProducer(
    producer: KafkaProducer[IO, String, Array[Byte]],
    normalizedEventsTopic: String,
    dlqTopic: String
) extends EventProducer {
  override def publishNormalized(envelope: EventEnvelope): IO[Unit] =
    val key = partitionKey(envelope)
    val record = ProducerRecord(
      topic = normalizedEventsTopic,
      key = key,
      value = envelope.toByteArray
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
          .getOrElse(envelope.eventId)

      case EventEnvelope.Payload.Empty =>
        envelope.eventId
    }

  override def publishDlq(
      rawPayload: String,
      error: NormalizationError
  ): IO[Unit] =
    val dlqHeaders = Headers(
      Header("error-type", error.getClass.getSimpleName),
      Header("error-message", error.toString)
    )
    val record = ProducerRecord(
      topic = dlqTopic,
      key = "",
      value = rawPayload.getBytes(StandardCharsets.UTF_8)
    ).withHeaders(dlqHeaders)

    producer.produce(ProducerRecords.one(record)).flatten.void
}


object Fs2KafkaEventProducer {
  def resource(config: KafkaConfig): Resource[IO, EventProducer] = {
    val settings = ProducerSettings[IO, String, Array[Byte]]
      .withBootstrapServers(config.bootstrapServers)
      .withAcks(Acks.All)
      .withEnableIdempotence(true)

    KafkaProducer.resource(settings).map { producer =>
      new Fs2KafkaEventProducer(
        producer = producer,
        normalizedEventsTopic = config.normalizedEventsTopic,
        dlqTopic = config.rawDlqTopic
      )
    }
  }
}
