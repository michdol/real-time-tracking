package normalizer.fluentfloat

import io.circe.{Decoder, Json}
import normalizer.NormalizationError


final case class EventAttribute(name: String, value: Json)
    derives io.circe.Decoder


final case class EventRelationship(objectId: String, qualifier: String)
    derives io.circe.Decoder


final case class FluentFloatEvent(
    id: String,
    `type`: String,
    time: String,
    attributes: List[EventAttribute],
    relationships: List[EventRelationship]
) derives io.circe.Decoder {
  def stringAttribute(attrName: String): Option[String] =
    attributes
      .find(attr => attr.name == attrName)
      .flatMap(attr => attr.value.asString)

  def relationshipIds(qualifierName: String): List[String] =
    relationships
      .filter(_.qualifier == qualifierName)
      .map(rel => rel.objectId)
}


enum FluentFloatEventType(val raw: String) {
  case RegisterCustomerOrder
      extends FluentFloatEventType("Register Customer Order")
  case CreateBookingRequest
      extends FluentFloatEventType("Create Booking Request")
  case ConfirmBookingAndVehicles
      extends FluentFloatEventType("Confirm Booking & Vehicles")
  case IssueContainerReleaseOrder
      extends FluentFloatEventType("Issue Container Release Order")
}


object FluentFloatEventType {
  def fromString(
      raw: String
  ): Either[NormalizationError, FluentFloatEventType] =
    values
      .find(_.raw == raw)
      .toRight(NormalizationError.UnknownEventType(raw))
}
