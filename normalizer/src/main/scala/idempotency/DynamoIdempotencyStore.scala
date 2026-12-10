package idempotency

import cats.effect.IO
import scala.jdk.CollectionConverters.*
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import software.amazon.awssdk.services.dynamodb.model.{
  AttributeValue,
  PutItemRequest,
  GetItemRequest
}


class DynamoIdempotencyStore(
    client: DynamoDbAsyncClient,
    tableName: String,
    ttlSeconds: Long
) extends IdempotencyStore {

  override def exists(eventId: String): IO[Boolean] = {
    val request = GetItemRequest
      .builder()
      .tableName(tableName)
      .key(
        Map("event_id" -> AttributeValue.builder().s(eventId).build()).asJava
      )
      .build()

    IO.fromCompletableFuture(IO.delay(client.getItem(request)))
      .map(_.hasItem)
  }

  override def record(eventId: String): IO[Unit] =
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
        .build()

      _ <- IO
        .fromCompletableFuture(IO.delay(client.putItem(request)))
        .void
    } yield ()

}
