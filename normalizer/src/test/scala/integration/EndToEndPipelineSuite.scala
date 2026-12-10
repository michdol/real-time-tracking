package integration

import cats.effect.{IO, Resource}
import com.dimafeng.testcontainers.{KafkaContainer, LocalStackContainer}
import com.dimafeng.testcontainers.lifecycle.and
import com.dimafeng.testcontainers.munit.TestContainersForAll
import config.KafkaConfig
import dcsa.tracking.v1.event.EventEnvelope
import fs2.kafka.*
import idempotency.DynamoIdempotencyStore
import kafka.{Fs2KafkaEventProducer, NormalizerStream}
import munit.CatsEffectSuite
import normalizer.fluentfloat.FluentFloatNormalizer
import org.apache.kafka.clients.admin.NewTopic
import org.testcontainers.containers.localstack.LocalStackContainer.Service
import org.testcontainers.utility.DockerImageName
import scala.concurrent.duration.*
import scala.io.Source
import scala.util.Using
import software.amazon.awssdk.auth.credentials.{
  AwsBasicCredentials,
  StaticCredentialsProvider
}
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import software.amazon.awssdk.services.dynamodb.model.*


class EndToEndPipelineIntegrationSuite
    extends CatsEffectSuite
    with TestContainersForAll {

  override type Containers = KafkaContainer and LocalStackContainer

  override def startContainers(): Containers = {
    val kafka = KafkaContainer
      .Def(DockerImageName.parse("apache/kafka-native:3.8.0"))
      .start()
    val localstack = LocalStackContainer
      .Def(
        dockerImageName = DockerImageName.parse("localstack/localstack:3.8"),
        services = Seq(Service.DYNAMODB)
      )
      .start()
    kafka and localstack
  }

  private val rawTopic = "raw-events"
  private val normalizedTopic = "dcsa-events"
  private val dlqTopic = "raw-events-dlq"
  private val tableName = "idempotency-e2e"
  private val ttlSeconds = 3600L

  private def loadFixture(path: String): String =
    Using.resource(Source.fromResource(path))(_.mkString)

  private def makeDynamoClient(
      localstack: LocalStackContainer
  ): Resource[IO, DynamoDbAsyncClient] =
    Resource.fromAutoCloseable(
      IO.delay(
        DynamoDbAsyncClient
          .builder()
          .endpointOverride(
            localstack.container.getEndpointOverride(Service.DYNAMODB)
          )
          .region(Region.EU_CENTRAL_1)
          .credentialsProvider(
            StaticCredentialsProvider.create(
              AwsBasicCredentials.create("test", "test")
            )
          )
          .build()
      )
    )

  private def ensureTable(client: DynamoDbAsyncClient): IO[Unit] = {
    val createReq = CreateTableRequest
      .builder()
      .tableName(tableName)
      .keySchema(
        KeySchemaElement
          .builder()
          .attributeName("event_id")
          .keyType(KeyType.HASH)
          .build()
      )
      .attributeDefinitions(
        AttributeDefinition
          .builder()
          .attributeName("event_id")
          .attributeType(ScalarAttributeType.S)
          .build()
      )
      .billingMode(BillingMode.PAY_PER_REQUEST)
      .build()

    val describeReq =
      DescribeTableRequest.builder().tableName(tableName).build()

    IO.fromCompletableFuture(IO.delay(client.createTable(createReq)))
      .recover { case _: ResourceInUseException => () } *>
      IO.fromCompletableFuture(
        IO.delay(client.waiter().waitUntilTableExists(describeReq))
      ).void
  }

  private def createTopics(bootstrapServers: String): IO[Unit] =
    KafkaAdminClient
      .resource[IO](AdminClientSettings(bootstrapServers))
      .use { admin =>
        admin.createTopics(
          List(
            new NewTopic(rawTopic, 1, 1.toShort),
            new NewTopic(normalizedTopic, 1, 1.toShort),
            new NewTopic(dlqTopic, 1, 1.toShort)
          )
        )
      }

  test(
    "end-to-end pipeline normalizes fan-out events, suppresses duplicates via DynamoDB, and routes invalid JSON to DLQ"
  ) {
    withContainers { case kafka and localstack =>
      val bootstrapServers = kafka.bootstrapServers

      val kafkaConfig = KafkaConfig(
        bootstrapServers = bootstrapServers,
        group = "normalizer-e2e-group",
        saslUsername = "",
        saslPassword = "",
        rawEventsTopic = rawTopic,
        rawDlqTopic = dlqTopic,
        normalizedEventsTopic = normalizedTopic,
        schemaRegistryUrl = None
      )

      val validFanoutJson =
        loadFixture("fixtures/fluentfloat/confirm_booking.json")
      val invalidJson = "{not-valid-json"

      val rawProducerResource = KafkaProducer.resource(
        ProducerSettings[IO, String, String]
          .withBootstrapServers(bootstrapServers)
      )

      val resources = for {
        dynamoClient <- makeDynamoClient(localstack)
        producer <- Fs2KafkaEventProducer.resource(kafkaConfig)
        rawProducer <- rawProducerResource
      } yield (dynamoClient, producer, rawProducer)

      resources.use { case (dynamoClient, producer, rawProducer) =>
        val store =
          new DynamoIdempotencyStore(dynamoClient, tableName, ttlSeconds)
        val normalizer = new FluentFloatNormalizer()
        val stream = new NormalizerStream(normalizer, store, producer)

        for {
          _ <- ensureTable(dynamoClient)
          _ <- createTopics(bootstrapServers)

          _ <- stream.run(kafkaConfig).background.use { _ =>
            for {
              // 1. Publish valid fan-out event (3 envelopes)
              _ <- rawProducer
                .produce(
                  ProducerRecords.one(
                    ProducerRecord(rawTopic, "k1", validFanoutJson)
                  )
                )
                .flatten
              // 2. Publish exact same event again (should be suppressed by DynamoDB)
              _ <- rawProducer
                .produce(
                  ProducerRecords.one(
                    ProducerRecord(rawTopic, "k1", validFanoutJson)
                  )
                )
                .flatten
              // 3. Publish malformed JSON (should route to DLQ)
              _ <- rawProducer
                .produce(
                  ProducerRecords.one(
                    ProducerRecord(rawTopic, "k2", invalidJson)
                  )
                )
                .flatten

              // 4. Consume normalized Protobuf envelopes from output topic
              normalizedRecords <- KafkaConsumer
                .stream(
                  ConsumerSettings[IO, String, Array[Byte]]
                    .withBootstrapServers(bootstrapServers)
                    .withGroupId("e2e-verifier-normalized")
                    .withAutoOffsetReset(AutoOffsetReset.Earliest)
                )
                .subscribeTo(normalizedTopic)
                .records
                .take(3)
                .compile
                .toList
                .timeout(20.seconds)

              // 5. Verify no 4th duplicate message arrives on output topic
              extraRecord <- KafkaConsumer
                .stream(
                  ConsumerSettings[IO, String, Array[Byte]]
                    .withBootstrapServers(bootstrapServers)
                    .withGroupId("e2e-verifier-no-dups")
                    .withAutoOffsetReset(AutoOffsetReset.Earliest)
                )
                .subscribeTo(normalizedTopic)
                .records
                .drop(3)
                .head
                .compile
                .last
                .timeoutTo(2.seconds, IO.pure(None))

              // 6. Consume DLQ message
              dlqRecords <- KafkaConsumer
                .stream(
                  ConsumerSettings[IO, String, String]
                    .withBootstrapServers(bootstrapServers)
                    .withGroupId("e2e-verifier-dlq")
                    .withAutoOffsetReset(AutoOffsetReset.Earliest)
                )
                .subscribeTo(dlqTopic)
                .records
                .take(1)
                .compile
                .toList
                .timeout(15.seconds)
            } yield {
              val envelopes = normalizedRecords
                .map(r => EventEnvelope.parseFrom(r.record.value))
              assertEquals(envelopes.size, 3)
              assertEquals(
                envelopes.map(_.eventId),
                List(
                  "ff:conf_bkg_td1:shipment:td1",
                  "ff:conf_bkg_td1:transport:vh1",
                  "ff:conf_bkg_td1:transport:vh4"
                )
              )
              assertEquals(extraRecord, None)

              assertEquals(dlqRecords.size, 1)
              assertEquals(dlqRecords.head.record.value, invalidJson)
            }
          }
        } yield ()
      }
    }
  }
}
