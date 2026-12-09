package idempotency

import cats.effect.IO
import scala.jdk.CollectionConverters.*
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import software.amazon.awssdk.services.dynamodb.model.{
  AttributeValue,
  ConditionalCheckFailedException,
  PutItemRequest
}


class DynamoIdempotencyStore(
    client: DynamoDbAsyncClient,
    tableName: String,
    ttlSeconds: Long
) extends IdempotencyStore {

  override def tryAcquire(eventId: String): IO[Boolean] =
    for {
      now <- IO.realTimeInstant
      expiresAt = now.getEpochSecond + ttlSeconds
      item = Map(
        "event_id" -> AttributeValue.builder().s(eventId).build(),
        "ttl" -> AttributeValue.builder().n(expiresAt.toString).build()
      ).asJava

      request = PutItemRequest
        .builder()
        .tableName(tableName)
        .item(item)
        .conditionExpression("attribute_not_exists(event_id)")
        .build()

      acquired <- IO
        .fromCompletableFuture(IO.delay(client.putItem(request)))
        .as(true)
        .recover { case _: ConditionalCheckFailedException =>
          false
        }
    } yield acquired
}
