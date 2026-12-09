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
      alreadyProcessed <- idempotencyStore.exists(envelope.eventId)
      _ <-
        if (alreadyProcessed) IO.unit
        else
          producer.publishNormalized(envelope) *> idempotencyStore.record(
            envelope.eventId
          )
    } yield ()

  private def processMessage(rawValue: String): IO[Unit] =
    normalizer.normalize(rawValue) match {
      case Left(error)      => producer.publishDlq(rawValue, error)
      case Right(envelopes) => envelopes.traverse_(publishIfNew)
    }

  def pipeline[A, B](
      extractValue: A => String,
      extractOffset: A => B
  ): Pipe[IO, A, B] =
    records =>
      records.evalMap { item =>
        processMessage(extractValue(item)).as(extractOffset(item))
      }

  def run(kafkaConfig: KafkaConfig): IO[Unit] =
    KafkaConsumer
      .stream(NormalizerStream.consumerSettings(kafkaConfig))
      .subscribeTo(kafkaConfig.rawEventsTopic)
      .records
      .through(pipeline(_.record.value, _.offset))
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
