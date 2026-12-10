package normalizer

import dcsa.tracking.v1.event.EventEnvelope
import munit.FunSuite


class NormalizerRouterSuite extends FunSuite {
  private val stubNormalizer: Normalizer =
    (rawPayload: String) =>
      Right(List(EventEnvelope(eventId = s"stub:$rawPayload")))

  val router = NormalizerRouter(
    Map(
      "stub" -> stubNormalizer
    )
  )

  test("getNormalizer returns correct normalizer") {
    assertEquals(router.getNormalizer("stub"), Right(stubNormalizer))
    assertEquals(router.getNormalizer("STUB"), Right(stubNormalizer))
    assertEquals(router.getNormalizer(" STUB "), Right(stubNormalizer))
  }

  test("getNormalizer invalid provider - UnsupportedSource") {
    assertEquals(
      router.getNormalizer("invalid"),
      Left(NormalizationError.UnsupportedSource("invalid"))
    )
  }

  test("getNormalizer missing provider - MissingProviderKey") {
    assertEquals(
      router.getNormalizer(""),
      Left(NormalizationError.MissingProviderKey())
    )
  }
}
