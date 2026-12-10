package main

import java.net.URI
import cats.effect.{IOApp, IO, Resource}
import config.{AppConfig, DynamoDBConfig}
import kafka.{Fs2KafkaEventProducer, NormalizerStream}
import idempotency.DynamoIdempotencyStore
import normalizer.fluentfloat.FluentFloatNormalizer

import software.amazon.awssdk.auth.credentials.{
  AwsBasicCredentials,
  StaticCredentialsProvider
}
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import org.typelevel.log4cats.slf4j.Slf4jLogger


object Main extends IOApp.Simple {
  override def run: IO[Unit] =
    for {
      config <- AppConfig.load
      logger <- Slf4jLogger.create[IO]

      resources =
        for {
          dynamoClient <- dynamoClientResource(config.dynamodb)
          producer <- Fs2KafkaEventProducer.resource(config.kafka)
        } yield (dynamoClient, producer)

      _ <- resources.use { case (dynamoClient, producer) =>
        val store = new DynamoIdempotencyStore(
          dynamoClient,
          config.dynamodb.tableName,
          config.dynamodb.ttlSeconds
        )
        val normalizer = new FluentFloatNormalizer()
        val stream = new NormalizerStream(normalizer, store, producer, logger)

        logger.info("Resources ready, running stream") *>
          stream.run(config.kafka)
      }
    } yield ()

  private def dynamoClientResource(
      config: DynamoDBConfig
  ): Resource[IO, DynamoDbAsyncClient] =
    Resource.fromAutoCloseable(
      IO.delay {
        val baseBuilder =
          DynamoDbAsyncClient.builder().region(Region.of(config.region))

        val configureBuilder = config.endpoint match {
          case Some(url) =>
            baseBuilder
              .endpointOverride(URI.create(url))
              .credentialsProvider(
                StaticCredentialsProvider.create(
                  AwsBasicCredentials.create("test", "test")
                )
              )
          case None =>
            baseBuilder
        }

        configureBuilder.build()
      }
    )
}
