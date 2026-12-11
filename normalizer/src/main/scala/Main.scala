package main

import java.net.URI
import cats.effect.{IOApp, IO, Resource}
import config.{AppConfig, DynamoDBConfig}
import kafka.{Fs2KafkaEventProducer, NormalizerStream}
import idempotency.DynamoIdempotencyStore
import normalizer.NormalizerRouter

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
        val router = NormalizerRouter.buildRouter()
        val stream = new NormalizerStream(router, store, producer, logger)

        logger.info(
          s"Starting normalizer service: bootstrap=${config.kafka.bootstrapServers} rawTopic=${config.kafka.rawEventsTopic} normalizedTopic=${config.kafka.normalizedEventsTopic} dlqTopic=${config.kafka.rawDlqTopic} dynamoTable=${config.dynamodb.tableName} region=${config.dynamodb.region}"
        ) *>
          stream
            .run(config.kafka)
            .guarantee(
              logger.info("Normalizer stream shutting")
            )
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
