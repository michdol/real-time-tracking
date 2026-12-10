package kafka

import cats.effect.{IO, Ref}
import dcsa.tracking.v1.event.EventEnvelope
import fs2.Stream
import idempotency.IdempotencyStore
import munit.CatsEffectSuite
import normalizer.{NormalizationError, Normalizer, NormalizerRouter}


class NormalizerStreamSuite extends CatsEffectSuite {

  private final case class TestRecord(
      key: Option[String],
      value: String,
      offset: Long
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
      dlqRef: Ref[IO, List[(String, NormalizationError, String)]]
  ) extends EventProducer {

    override def publishNormalized(envelope: EventEnvelope): IO[Unit] =
      normalizedRef.update(_ :+ envelope)

    override def publishDlq(
        rawPayload: String,
        error: NormalizationError,
        key: String
    ): IO[Unit] =
      dlqRef.update(_ :+ (rawPayload, error, key))

    def publishedNormalized: IO[List[EventEnvelope]] = normalizedRef.get
    def publishedDlq: IO[List[(String, NormalizationError, String)]] =
      dlqRef.get
  }


  private object FakeEventProducer {
    def create: IO[FakeEventProducer] =
      for {
        normRef <- Ref.of[IO, List[EventEnvelope]](Nil)
        dlqRef <- Ref.of[IO, List[(String, NormalizationError, String)]](Nil)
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
      stream = new NormalizerStream(router, store, producer)

      offsets <- Stream
        .emit(TestRecord(Some(stubProvider), "fanout-valid", offset = 0L))
        .through(stream.pipeline(_.key, _.value, _.offset))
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
      stream = new NormalizerStream(router, store, producer)

      records = List(
        TestRecord(Some(stubProvider), "single-valid", offset = 0L),
        TestRecord(Some(stubProvider), "single-valid", offset = 1L)
      )

      offsets <- Stream
        .emits(records)
        .through(stream.pipeline(_.key, _.value, _.offset))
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
      stream = new NormalizerStream(router, store, producer)

      offsets <- Stream
        .emit(TestRecord(Some(stubProvider), "fanout-valid", offset = 10L))
        .through(stream.pipeline(_.key, _.value, _.offset))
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
    "DLQ routing sends invalid payloads to DLQ without touching idempotency store or halting stream"
  ) {
    for {
      store <- FakeIdempotencyStore.create()
      producer <- FakeEventProducer.create
      stream = new NormalizerStream(router, store, producer)

      records = List(
        TestRecord(Some(stubProvider), "invalid-json", offset = 0L),
        TestRecord(Some(stubProvider), "single-valid", offset = 1L)
      )

      offsets <- Stream
        .emits(records)
        .through(stream.pipeline(_.key, _.value, _.offset))
        .compile
        .toList
      published <- producer.publishedNormalized
      dlq <- producer.publishedDlq
      acquired <- store.acquiredIds
    } yield {
      assertEquals(
        dlq,
        List(
          (
            "invalid-json",
            NormalizationError.InvalidJson("parse error"),
            stubProvider
          )
        )
      )
      assertEquals(published, List(env1))
      assertEquals(acquired, Set("evt-1"))
      assertEquals(offsets, List(0L, 1L))
    }
  }
}
