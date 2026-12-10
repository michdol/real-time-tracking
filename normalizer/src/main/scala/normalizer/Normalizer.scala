package normalizer

import dcsa.tracking.v1.event.EventEnvelope

enum NormalizationError(val message: String):
  case InvalidJson(details: String)
      extends NormalizationError(s"Invalid JSON: $details")
  case MissingField(field: String)
      extends NormalizationError(s"Missing required field: $field")
  case UnknownEventType(code: String)
      extends NormalizationError(s"Unknown event type: $code")
  case MissingProviderKey()
      extends NormalizationError("Provider key is required")
  case UnsupportedSource(source: String)
      extends NormalizationError(s"Unsupported source: $source")


trait Normalizer:
  def normalize(
      rawPayload: String
  ): Either[NormalizationError, List[EventEnvelope]]
