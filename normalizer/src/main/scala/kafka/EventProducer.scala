package kafka

import cats.effect.IO
import dcsa.tracking.v1.event.EventEnvelope
import normalizer.NormalizationError


/** Abstraction for publishing normalized DCSA events and failed raw payloads to
  * Kafka.
  */
trait EventProducer {

  /** Serializes a normalized `EventEnvelope` to Protobuf wire format and
    * publishes it to the output topic.
    *
    * @param envelope
    *   validated DCSA event envelope to publish
    * @return
    *   an `IO` that completes only after the Kafka broker acknowledges the
    *   write; fails the `IO` on broker/network errors so consumer offsets are
    *   not committed
    */
  def publishNormalized(envelope: EventEnvelope): IO[Unit]

  /** Publishes an unparseable or invalid raw event to the dead-letter queue
    * (DLQ) topic along with error metadata.
    *
    * @param rawPayload
    *   original raw JSON string consumed from the input topic
    * @param error
    *   domain error explaining why normalization failed
    * @param key
    *   key of the processed message
    * @return
    *   an `IO` that completes once the DLQ record is acknowledged by the broker
    */
  def publishDlq(
      rawPayload: String,
      error: NormalizationError,
      key: String,
      sourceTopic: String,
      sourcePartition: Int,
      sourceOffset: Long
  ): IO[Unit]
}
