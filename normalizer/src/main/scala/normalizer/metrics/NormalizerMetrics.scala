package normalizer.metrics

import cats.effect.IO
import cats.syntax.all.*
import org.typelevel.otel4s.Attribute
import org.typelevel.otel4s.metrics.{Counter, Histogram, Meter}
import java.util.concurrent.TimeUnit


final class NormalizerMetrics(
    consumed: Counter[IO, Long],
    published: Counter[IO, Long],
    duplicates: Counter[IO, Long],
    dlq: Counter[IO, Long],
    latency: Histogram[IO, Double]
) {
  def recordConsumed(provider: String): IO[Unit] =
    consumed.inc(Attribute("provider", provider))

  def recordPublished(eventType: String): IO[Unit] =
    published.inc(Attribute("dcsa_event_type", eventType))

  def recordDuplicate: IO[Unit] =
    duplicates.inc()

  def recordDlq(errorType: String): IO[Unit] =
    dlq.inc(Attribute("error_type", errorType))

  def timeProcessing[A](fa: IO[A]): IO[A] =
    latency.recordDuration(TimeUnit.MILLISECONDS).surround(fa)
}


object NormalizerMetrics {
  def create(meter: Meter[IO]): IO[NormalizerMetrics] =
    for {
      consumed <- meter.counter[Long]("normalizer.events.consumed").create
      published <- meter.counter[Long]("normalizer.events.published").create
      duplicates <- meter.counter[Long]("normalizer.events.duplicates").create
      dlq <- meter.counter[Long]("normalizer.events.dlq").create
      latency <- meter
        .histogram[Double]("normalizer.processing.duration.ms")
        .create
    } yield new NormalizerMetrics(consumed, published, duplicates, dlq, latency)

  // Instance for unit tests
  def noop: IO[NormalizerMetrics] =
    create(Meter.noop[IO])
}
