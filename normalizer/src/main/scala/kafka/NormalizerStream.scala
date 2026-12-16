package kafka

import cats.effect.IO
import cats.syntax.all.*
import config.KafkaConfig
import dcsa.tracking.v1.event.EventEnvelope
import fs2.Pipe
import fs2.kafka.*
import normalizer.{NormalizerRouter, NormalizationError}
import normalizer.metrics.NormalizerMetrics
import idempotency.IdempotencyStore
import scala.concurrent.duration.*
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.noop.NoOpLogger


class NormalizerStream(
    router: NormalizerRouter,
    idempotencyStore: IdempotencyStore,
    producer: EventProducer,
    logger: Logger[IO] = NoOpLogger[IO],
    metrics: NormalizerMetrics
) {

  private def publishIfNew(envelope: EventEnvelope): IO[Unit] =
    for {
      alreadyProcessed <- idempotencyStore.exists(envelope.eventId)
      _ <-
        if (alreadyProcessed)
          metrics.recordDuplicate *>
            logger.info(s"Skipping duplicate eventId=${envelope.eventId}") *>
            IO.unit
        else
          producer.publishNormalized(envelope) *> idempotencyStore.record(
            envelope.eventId
          ) *> metrics.recordPublished(envelope.payload.getClass.getSimpleName)
    } yield ()

  private def processMessage(
      record: ConsumerRecord[Option[String], String]
  ): IO[Unit] =
    metrics.timeProcessing {
      metrics.recordConsumed(
        record.key.getOrElse("Provider Key is missing")
      ) *> {
        record.key match {
          case None =>
            val error = NormalizationError.MissingProviderKey()
            producer.publishDlq(
              record.value,
              error,
              "Provider Key is missing",
              record.topic,
              record.partition,
              record.offset
            ) *> metrics.recordDlq(error.getClass.getSimpleName)
          case Some(p) =>
            router.route(p, record.value) match {
              case Left(error) =>
                producer.publishDlq(
                  record.value,
                  error,
                  p,
                  record.topic,
                  record.partition,
                  record.offset
                ) *> metrics.recordDlq(error.getClass.getSimpleName)
              case Right(envelopes) => envelopes.traverse_(publishIfNew)
            }
        }
      }
    }

  def pipeline[A, B](
      extractRecord: A => ConsumerRecord[Option[String], String],
      extractOffset: A => B
  ): Pipe[IO, A, B] =
    records =>
      // Use this to scale to 32 concurrent fibers
      // Note: this requires different IdempotencyStore design
      // with lock aquire, and release on failure to publish to output topic
      // records.parEvalMap(32) { item =>
      records.evalMap { item =>
        processMessage(extractRecord(item)).as(
          extractOffset(item)
        )
      }

  def run(kafkaConfig: KafkaConfig): IO[Unit] =
    KafkaConsumer
      .stream(NormalizerStream.consumerSettings(kafkaConfig))
      .subscribeTo(kafkaConfig.rawEventsTopic)
      .records
      .through(pipeline(_.record, _.offset))
      .through(commitBatchWithin[IO](500, 5.seconds))
      .compile
      .drain

}


object NormalizerStream {
  def consumerSettings(
      kafkaConfig: KafkaConfig
  ): ConsumerSettings[IO, Option[String], String] =
    ConsumerSettings[IO, Option[String], String]
      .withBootstrapServers(kafkaConfig.bootstrapServers)
      .withGroupId(kafkaConfig.group)
      .withAutoOffsetReset(AutoOffsetReset.Earliest)
      .withEnableAutoCommit(false)
      .withProperties(kafkaConfig.saslProperties)
}
