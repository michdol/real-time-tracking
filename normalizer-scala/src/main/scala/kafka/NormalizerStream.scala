package kafka

import cats.effect.IO
import cats.syntax.all.*
import config.KafkaConfig
import dcsa.tracking.v1.event.EventEnvelope
import fs2.Pipe
import fs2.kafka.*
import normalizer.Normalizer
import idempotency.IdempotencyStore
import scala.concurrent.duration.*


class NormalizerStream(
    normalizer: Normalizer,
    idempotencyStore: IdempotencyStore,
    producer: EventProducer
) {

  private def publishIfNew(envelope: EventEnvelope): IO[Unit] =
    for {
      acquired <- idempotencyStore.tryAcquire(envelope.eventId)
      _ <- if (acquired) producer.publishNormalized(envelope) else IO.unit
    } yield ()

  private def processMessage(rawValue: String): IO[Unit] =
    normalizer.normalize(rawValue) match {
      case Left(error)      => producer.publishDlq(rawValue, error)
      case Right(envelopes) => envelopes.traverse_(publishIfNew)
    }

  def pipeline: Pipe[
    IO,
    CommittableConsumerRecord[IO, String, String],
    CommittableOffset[IO]
  ] =
    records =>
      records.evalMap { committable =>
        val rawValue = committable.record.value
        processMessage(rawValue).as(committable.offset)
      }

  def run(kafkaConfig: KafkaConfig): IO[Unit] =
    KafkaConsumer
      .stream(NormalizerStream.consumerSettings(kafkaConfig))
      .subscribeTo(kafkaConfig.rawEventsTopic)
      .records
      .through(pipeline)
      .through(commitBatchWithin[IO](500, 5.seconds))
      .compile
      .drain

}


object NormalizerStream {
  def consumerSettings(
      kafkaConfig: KafkaConfig
  ): ConsumerSettings[IO, String, String] =
    ConsumerSettings[IO, String, String]
      .withBootstrapServers(kafkaConfig.bootstrapServers)
      .withGroupId(kafkaConfig.group)
      .withAutoOffsetReset(AutoOffsetReset.Earliest)
      .withEnableAutoCommit(false)
}
