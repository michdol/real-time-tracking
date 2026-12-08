package normalizer

import cats.effect.*
import cats.syntax.all.*
import fs2.Stream
import fs2.kafka.*
import io.circe.parser.*
import java.nio.file.{Files, Paths, StandardOpenOption}
import scala.concurrent.duration.*
import dcsa.tracking.v1.event.*

object Main extends IOApp.Simple:

  private val healthPath = Paths.get("/tmp/healthy")
  // Concurrent heartbeat fiber so k3s livenessProbe stays green while stream is active
  private def healthHeartbeat: Resource[IO, Unit] =
    val touch = IO.blocking {
      Files.write(
        healthPath,
        Array.emptyByteArray,
        StandardOpenOption.CREATE,
        StandardOpenOption.TRUNCATE_EXISTING
      )
    }.void

    val stream =
      Stream.eval(touch) ++ Stream.fixedRate[IO](10.seconds).evalMap(_ => touch)
    stream.compile.drain.background.void.onFinalize(
      IO.blocking(Files.deleteIfExists(healthPath)).void
    )

  private def buildConsumerSettings(
      cfg: AppConfig
  ): ConsumerSettings[IO, String, String] =
    val base = ConsumerSettings[IO, String, String]
      .withAutoOffsetReset(AutoOffsetReset.Earliest)
      .withBootstrapServers(cfg.bootstrapServers)
      .withGroupId(cfg.consumerGroup)
      .withProperty("group.instance.id", cfg.instanceId) // Static membership

    (cfg.saslUsername, cfg.saslPassword) match
      case (Some(user), Some(pass)) =>
        base
          .withProperty("security.protocol", "SASL_PLAINTEXT")
          .withProperty("sasl.mechanism", "PLAIN")
          .withProperty(
            "sasl.jaas.config",
            s"""org.apache.kafka.common.security.plain.PlainLoginModule required username="$user" password="$pass";"""
          )
      case _ => base

  private def buildProducerSettings(
      cfg: AppConfig
  ): ProducerSettings[IO, String, String] =
    val base = ProducerSettings[IO, String, String]
      .withBootstrapServers(cfg.bootstrapServers)
      .withEnableIdempotence(true)

    (cfg.saslUsername, cfg.saslPassword) match
      case (Some(user), Some(pass)) =>
        base
          .withProperty("security.protocol", "SASL_PLAINTEXT")
          .withProperty("sasl.mechanism", "PLAIN")
          .withProperty(
            "sasl.jaas.config",
            s"""org.apache.kafka.common.security.plain.PlainLoginModule required username="$user" password="$pass";"""
          )
      case _ => base

  // Replace String value serializer with ScalaPB + Confluent Protobuf serializer once .proto is linked
  private def normalizePayload(rawJson: String): Either[String, String] =
    parse(rawJson) match
      case Left(err)   => Left(s"Invalid JSON: ${err.message}")
      case Right(json) =>
        Right(
          json.noSpaces
        ) // Map to your ScalaPB EventEnvelope case class here

  override def run: IO[Unit] =
    for
      cfg <- AppConfig.load
      _ <- IO.println(
        s"Starting Scala Normalizer -> brokers=${cfg.bootstrapServers}, topic=${cfg.rawTopic}"
      )
      _ <- healthHeartbeat.use { _ =>
        KafkaProducer
          .stream(buildProducerSettings(cfg))
          .flatMap { producer =>
            KafkaConsumer
              .stream(buildConsumerSettings(cfg))
              .subscribeTo(cfg.rawTopic)
              .records
              .evalMap { committable =>
                val record = committable.record
                normalizePayload(record.value) match
                  case Right(normalized) =>
                    val out = ProducerRecords.one(
                      ProducerRecord(
                        cfg.normalizedTopic,
                        record.key,
                        normalized
                      )
                    )
                    producer.produce(out).flatten.as(committable.offset)

                  case Left(reason) =>
                    IO.println(s"Routing poison pill to DLQ: $reason") *> {
                      val dlq = ProducerRecords.one(
                        ProducerRecord(cfg.dlqTopic, record.key, record.value)
                      )
                      producer.produce(dlq).flatten.as(committable.offset)
                    }
              }
              // Batches and commits offsets every 500 records or 5 seconds
              .through(commitBatchWithin(500, 5.seconds))
          }
          .compile
          .drain
      }
    yield ()
