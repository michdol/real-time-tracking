package idempotency

import scala.jdk.CollectionConverters.*
import cats.effect.{IO, Resource}
import com.dimafeng.testcontainers.LocalStackContainer
import com.dimafeng.testcontainers.munit.TestContainerForAll
import munit.CatsEffectSuite
import org.testcontainers.containers.localstack.LocalStackContainer.Service
import org.testcontainers.utility.DockerImageName
import software.amazon.awssdk.auth.credentials.{
  AwsBasicCredentials,
  StaticCredentialsProvider
}
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import software.amazon.awssdk.services.dynamodb.model.*


class DynamoIdempotencyStoreIntegrationSuite
    extends CatsEffectSuite
    with TestContainerForAll {

  override val containerDef: LocalStackContainer.Def =
    LocalStackContainer.Def(
      dockerImageName = DockerImageName.parse("localstack/localstack:3.8"),
      services = Seq(Service.DYNAMODB)
    )

  private val tableName = "idempotency-integration-test"
  private val ttlSeconds = 3600L

  private def makeClient(
      localstack: LocalStackContainer
  ): Resource[IO, DynamoDbAsyncClient] =
    Resource.fromAutoCloseable(
      IO.delay(
        DynamoDbAsyncClient
          .builder()
          .endpointOverride(
            localstack.container.getEndpointOverride(Service.DYNAMODB)
          )
          .region(Region.US_EAST_1)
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

  private def withStore[A](
      testBody: (DynamoDbAsyncClient, DynamoIdempotencyStore) => IO[A]
  ): IO[A] =
    withContainers { localstack =>
      makeClient(localstack).use { client =>
        val store = new DynamoIdempotencyStore(client, tableName, ttlSeconds)
        ensureTable(client) *> testBody(client, store)
      }
    }

  test("tryAcquire returns true for a new eventId and false for a duplicate") {
    withStore { (_, store) =>
      for {
        first <- store.tryAcquire("ff:reg_co2:shipment:co2")
        second <- store.tryAcquire("ff:reg_co2:shipment:co2")
      } yield {
        assertEquals(first, true)
        assertEquals(second, false)
      }
    }
  }

  test("tryAcquire stores expected ttl") {
    withStore { (client, store) =>
      val eventId = "ff:reg_co2:shipment:co3"
      val getReq = GetItemRequest
        .builder()
        .tableName(tableName)
        .key(
          Map("event_id" -> AttributeValue.builder().s(eventId).build()).asJava
        )
        .build()

      for {
        before <- IO.realTimeInstant
        acquired <- store.tryAcquire(eventId)
        response <- IO.fromCompletableFuture(IO.delay(client.getItem(getReq)))
        after <- IO.realTimeInstant
      } yield {
        assertEquals(acquired, true)
        assert(response.hasItem, "Expected item to exist in DynamoDB")

        val storedTtl = response.item().get("ttl").n().toLong
        assert(
          storedTtl >= before.getEpochSecond + ttlSeconds &&
            storedTtl <= after.getEpochSecond + ttlSeconds,
          s"Stored TTL $storedTtl was outside expected range [${before.getEpochSecond + ttlSeconds}, ${after.getEpochSecond + ttlSeconds}]"
        )
      }
    }
  }
}
