package kafka

import cats.effect.IO
import cats.syntax.all.*
import config.KafkaConfig
import dcsa.tracking.v1.event.EventEnvelope
import fs2.Pipe
import fs2.kafka.*
import normalizer.{NormalizerRouter, NormalizationError}
import idempotency.IdempotencyStore
import scala.concurrent.duration.*
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.noop.NoOpLogger


class NormalizerStream(
    router: NormalizerRouter,
    idempotencyStore: IdempotencyStore,
    producer: EventProducer,
    logger: Logger[IO] = NoOpLogger[IO]
) {

  private def publishIfNew(envelope: EventEnvelope): IO[Unit] =
    for {
      alreadyProcessed <- idempotencyStore.exists(envelope.eventId)
      _ <-
        if (alreadyProcessed)
          logger.info(s"Skipping duplicate eventId=${envelope.eventId}") *>
            IO.unit
        else
          producer.publishNormalized(envelope) *> idempotencyStore.record(
            envelope.eventId
          ) *> logger.info(
            s"Published normalized event eventId=${envelope.eventId}"
          )
    } yield ()

  private def processMessage(
      provider: Option[String],
      rawValue: String
  ): IO[Unit] =
    provider match {
      case None =>
        val error = NormalizationError.MissingProviderKey()
        logger.warn(s"Routing keyless message to DLQ: $error") *>
          producer.publishDlq(rawValue, error, "Provider Key is missing")
      case Some(p) =>
        router.route(p, rawValue) match {
          case Left(error) =>
            logger.warn(s"Routing invalid message to DLQ: $error") *>
              producer.publishDlq(rawValue, error, p)
          case Right(envelopes) => envelopes.traverse_(publishIfNew)
        }
    }

  def pipeline[A, B](
      extractKey: A => Option[String],
      extractValue: A => String,
      extractOffset: A => B
  ): Pipe[IO, A, B] =
    records =>
      records.evalMap { item =>
        processMessage(extractKey(item), extractValue(item)).as(
          extractOffset(item)
        )
      }

  def run(kafkaConfig: KafkaConfig): IO[Unit] =
    KafkaConsumer
      .stream(NormalizerStream.consumerSettings(kafkaConfig))
      .subscribeTo(kafkaConfig.rawEventsTopic)
      .records
      .through(pipeline(_.record.key, _.record.value, _.offset))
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
