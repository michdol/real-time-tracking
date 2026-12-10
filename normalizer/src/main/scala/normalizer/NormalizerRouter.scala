package normalizer

import dcsa.tracking.v1.event.EventEnvelope
import normalizer.fluentfloat.FluentFloatNormalizer


class NormalizerRouter(normalizers: Map[String, Normalizer]) {
  private val normalizedRegistry: Map[String, Normalizer] =
    normalizers.map { case (k, v) => k.trim.toLowerCase -> v }

  def getNormalizer(provider: String): Either[NormalizationError, Normalizer] =
    val key = Option(provider).map(_.trim.toLowerCase).filter(_.nonEmpty)

    key match {
      case None =>
        Left(NormalizationError.MissingProviderKey())
      case Some(p) =>
        normalizedRegistry
          .get(p)
          .toRight(NormalizationError.UnsupportedSource(p))
    }

  def route(
      provider: String,
      rawPayload: String
  ): Either[NormalizationError, List[EventEnvelope]] =
    getNormalizer(provider).flatMap(_.normalize(rawPayload))
}


object NormalizerRouter {
  def buildRouter(): NormalizerRouter =
    new NormalizerRouter(
      Map(
        "FluentFloat" -> FluentFloatNormalizer()
      )
    )

}
