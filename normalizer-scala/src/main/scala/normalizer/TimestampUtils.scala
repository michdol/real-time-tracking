package normalizer

import com.google.protobuf.timestamp.Timestamp
import java.time.Instant
import scala.util.Try


object TimestampUtils {
  def toProtoTimestamp(instant: Instant): Timestamp =
    Timestamp(seconds = instant.getEpochSecond, nanos = instant.getNano)

  def parseIso(isoString: String): Either[NormalizationError, Timestamp] =
    Try(Instant.parse(isoString)).toEither.left
      .map(err => NormalizationError.InvalidJson(err.getMessage))
      .map(instant => toProtoTimestamp(instant))
}
