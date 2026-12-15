package kafka

import cats.effect.{IO, Ref}
import dcsa.tracking.v1.event.EventEnvelope
import fs2.Stream
import fs2.kafka.ConsumerRecord
import idempotency.IdempotencyStore
import munit.CatsEffectSuite
import normalizer.{NormalizationError, Normalizer, NormalizerRouter}
import normalizer.metrics.NormalizerMetrics
import org.typelevel.log4cats.noop.NoOpLogger


class NormalizerStreamSuite extends CatsEffectSuite {

  private final case class DlqEntry(
      rawPayload: String,
      error: NormalizationError,
      key: String,
      sourceTopic: String,
      sourcePartition: Int,
      sourceOffset: Long
  )


  private def testRecord(
      key: Option[String],
      value: String,
      offset: Long,
      topic: String = "raw-events",
      partition: Int = 0
  ): ConsumerRecord[Option[String], String] =
    ConsumerRecord(
      topic = topic,
      partition = partition,
      offset = offset,
      key = key,
      value = value
    )


  private class FakeIdempotencyStore(seenRef: Ref[IO, Set[String]])
      extends IdempotencyStore {

    override def exists(eventId: String): IO[Boolean] =
      seenRef.get.map(_.contains(eventId))

    override def record(eventId: String): IO[Unit] =
      seenRef.update(_ + eventId)

    def acquiredIds: IO[Set[String]] = seenRef.get
  }


  private object FakeIdempotencyStore {
    def create(initial: Set[String] = Set.empty): IO[FakeIdempotencyStore] =
      Ref.of[IO, Set[String]](initial).map(new FakeIdempotencyStore(_))
  }


  private class FakeEventProducer(
      normalizedRef: Ref[IO, List[EventEnvelope]],
      dlqRef: Ref[IO, List[DlqEntry]]
  ) extends EventProducer {

    override def publishNormalized(envelope: EventEnvelope): IO[Unit] =
      normalizedRef.update(_ :+ envelope)

    override def publishDlq(
        rawPayload: String,
        error: NormalizationError,
        key: String,
        sourceTopic: String,
        sourcePartition: Int,
        sourceOffset: Long
    ): IO[Unit] =
      dlqRef.update(
        _ :+ DlqEntry(
          rawPayload = rawPayload,
          error = error,
          key = key,
          sourceTopic = sourceTopic,
          sourcePartition = sourcePartition,
          sourceOffset = sourceOffset
        )
      )

    def publishedNormalized: IO[List[EventEnvelope]] = normalizedRef.get
    def publishedDlq: IO[List[DlqEntry]] = dlqRef.get
  }


  private object FakeEventProducer {
    def create: IO[FakeEventProducer] =
      for {
        normRef <- Ref.of[IO, List[EventEnvelope]](Nil)
        dlqRef <- Ref.of[IO, List[DlqEntry]](Nil)
      } yield new FakeEventProducer(normRef, dlqRef)
  }


  private val env1 = EventEnvelope(eventId = "evt-1")
  private val env2 = EventEnvelope(eventId = "evt-2")
  private val env3 = EventEnvelope(eventId = "evt-3")

  private val stubNormalizer: Normalizer = {
    case "single-valid" => Right(List(env1))
    case "fanout-valid" => Right(List(env1, env2, env3))
    case "invalid-json" => Left(NormalizationError.InvalidJson("parse error"))
    case other          => Left(NormalizationError.UnknownEventType(other))
  }

  private val stubProvider = "stub-provider"
  private val router = new NormalizerRouter(
    Map(stubProvider -> stubNormalizer)
  )

  test(
    "1 -> N fan-out publishes all envelopes, records all IDs, and emits offset"
  ) {
    for {
      store <- FakeIdempotencyStore.create()
      producer <- FakeEventProducer.create
      metrics <- NormalizerMetrics.noop
      logger = NoOpLogger[IO]
      stream = new NormalizerStream(router, store, producer, logger, metrics)

      offsets <- Stream
        .emit(testRecord(Some(stubProvider), "fanout-valid", offset = 0L))
        .through(stream.pipeline(identity, _.offset))
        .compile
        .toList
      published <- producer.publishedNormalized
      dlq <- producer.publishedDlq
      acquired <- store.acquiredIds
    } yield {
      assertEquals(published, List(env1, env2, env3))
      assertEquals(dlq, Nil)
      assertEquals(acquired, Set("evt-1", "evt-2", "evt-3"))
      assertEquals(offsets, List(0L))
    }
  }

  test(
    "duplicate message suppresses re-publishing while still emitting offset"
  ) {
    for {
      store <- FakeIdempotencyStore.create()
      producer <- FakeEventProducer.create
      logger = NoOpLogger[IO]
      metrics <- NormalizerMetrics.noop
      stream = new NormalizerStream(router, store, producer, logger, metrics)

      records = List(
        testRecord(Some(stubProvider), "single-valid", offset = 0L),
        testRecord(Some(stubProvider), "single-valid", offset = 1L)
      )

      offsets <- Stream
        .emits(records)
        .through(stream.pipeline(identity, _.offset))
        .compile
        .toList
      published <- producer.publishedNormalized
      dlq <- producer.publishedDlq
    } yield {
      assertEquals(published, List(env1))
      assertEquals(dlq, Nil)
      assertEquals(offsets, List(0L, 1L))
    }
  }

  test(
    "partial fan-out retry publishes only missing envelopes when 1 of 3 was already acquired"
  ) {
    for {
      store <- FakeIdempotencyStore.create(initial = Set("evt-1"))
      producer <- FakeEventProducer.create
      logger = NoOpLogger[IO]
      metrics <- NormalizerMetrics.noop
      stream = new NormalizerStream(router, store, producer, logger, metrics)

      offsets <- Stream
        .emit(testRecord(Some(stubProvider), "fanout-valid", offset = 10L))
        .through(stream.pipeline(identity, _.offset))
        .compile
        .toList
      published <- producer.publishedNormalized
      acquired <- store.acquiredIds
    } yield {
      assertEquals(published, List(env2, env3))
      assertEquals(acquired, Set("evt-1", "evt-2", "evt-3"))
      assertEquals(offsets, List(10L))
    }
  }

  test(
    "DLQ routing sends invalid payloads with source coordinates without halting stream"
  ) {
    for {
      store <- FakeIdempotencyStore.create()
      producer <- FakeEventProducer.create
      logger = NoOpLogger[IO]
      metrics <- NormalizerMetrics.noop
      stream = new NormalizerStream(router, store, producer, logger, metrics)

      records = List(
        testRecord(
          Some(stubProvider),
          "invalid-json",
          offset = 0L,
          partition = 2
        ),
        testRecord(
          Some(stubProvider),
          "single-valid",
          offset = 1L,
          partition = 2
        )
      )

      offsets <- Stream
        .emits(records)
        .through(stream.pipeline(identity, _.offset))
        .compile
        .toList
      published <- producer.publishedNormalized
      dlq <- producer.publishedDlq
      acquired <- store.acquiredIds
    } yield {
      assertEquals(
        dlq,
        List(
          DlqEntry(
            rawPayload = "invalid-json",
            error = NormalizationError.InvalidJson("parse error"),
            key = stubProvider,
            sourceTopic = "raw-events",
            sourcePartition = 2,
            sourceOffset = 0L
          )
        )
      )
      assertEquals(published, List(env1))
      assertEquals(acquired, Set("evt-1"))
      assertEquals(offsets, List(0L, 1L))
    }
  }

  test(
    "missing or unsupported provider keys route to DLQ with source coordinates"
  ) {
    for {
      store <- FakeIdempotencyStore.create()
      producer <- FakeEventProducer.create
      logger = NoOpLogger[IO]
      metrics <- NormalizerMetrics.noop
      stream = new NormalizerStream(router, store, producer, logger, metrics)

      records = List(
        testRecord(None, "single-valid", offset = 5L),
        testRecord(Some("unknown-carrier"), "single-valid", offset = 6L)
      )

      offsets <- Stream
        .emits(records)
        .through(stream.pipeline(identity, _.offset))
        .compile
        .toList
      published <- producer.publishedNormalized
      dlq <- producer.publishedDlq
      acquired <- store.acquiredIds
    } yield {
      assertEquals(published, Nil)
      assertEquals(acquired, Set.empty)
      assertEquals(offsets, List(5L, 6L))
      assertEquals(dlq.size, 2)
      assertEquals(dlq(0).error, NormalizationError.MissingProviderKey())
      assertEquals(dlq(0).key, "Provider Key is missing")
      assertEquals(dlq(0).sourceOffset, 5L)
      assertEquals(dlq(1).key, "unknown-carrier")
      assertEquals(dlq(1).sourceOffset, 6L)
    }
  }
}
