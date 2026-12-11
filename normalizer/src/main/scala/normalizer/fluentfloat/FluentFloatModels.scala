package normalizer.fluentfloat

import com.google.protobuf.timestamp.Timestamp
import cats.data.NonEmptyList
import io.circe.{Decoder, Json}
import normalizer.{NormalizationError, TimestampUtils}
import dcsa.tracking.v1.event.EventClassifier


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

  def requireRelationshipId(
      qualifierName: String
  ): Either[NormalizationError, String] =
    relationshipIds(qualifierName).headOption.toRight(
      NormalizationError.MissingField(qualifierName)
    )

  def requireRelatedIds(
      qualifierName: String
  ): Either[NormalizationError, NonEmptyList[String]] =
    NonEmptyList
      .fromList(relationshipIdsEndWith(qualifierName))
      .toRight(NormalizationError.MissingField(qualifierName))

  def relationshipIdsEndWith(qualifierSuffix: String): List[String] =
    relationships
      .filter(_.qualifier.endsWith(qualifierSuffix))
      .map(rel => rel.objectId)

  def parseClassifier: EventClassifier =
    stringAttribute("Classifier") match {
      case Some("ACTUAL")    => EventClassifier.EVENT_CLASSIFIER_ACT
      case Some("PLANNED")   => EventClassifier.EVENT_CLASSIFIER_PLN
      case Some("ESTIMATED") => EventClassifier.EVENT_CLASSIFIER_EST
      case Some("REQUESTED") => EventClassifier.EVENT_CLASSIFIER_REQ
      case _                 => EventClassifier.EVENT_CLASSIFIER_UNSPECIFIED
    }

  def eventTime: Either[NormalizationError, Timestamp] =
    TimestampUtils.parseIso(time)

  def timestampAttribute(
      attrName: String
  ): Either[NormalizationError, Timestamp] =
    stringAttribute(attrName)
      .toRight(NormalizationError.MissingField(attrName))
      .flatMap(TimestampUtils.parseIso)

  def estimatedDeparture(
      vehicleId: String
  ): Either[NormalizationError, Timestamp] =
    timestampAttribute(s"$vehicleId Estimated Departure")

  def estimatedArrival: Either[NormalizationError, Timestamp] =
    timestampAttribute("Estimated Arrival Date")

  def arrival: Either[NormalizationError, Timestamp] =
    timestampAttribute("Arrival Date")

  def toFluentFloatEventType: Either[NormalizationError, FluentFloatEventType] =
    FluentFloatEventType.fromString(`type`)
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
  case PickUpEmptyContainer
      extends FluentFloatEventType("Pick Up Empty Container")
  case CollectGoods extends FluentFloatEventType("Collect Goods")
  case DriveToTerminal extends FluentFloatEventType("Drive to Terminal")
  case WeighContainerAndSubmitVGM
      extends FluentFloatEventType("Weigh Container & Submit VGM")
  case GateInFullAtTerminal
      extends FluentFloatEventType("Gate In Full at Terminal")
  case ClearExportCustoms extends FluentFloatEventType("Clear Export Customs")
  case SubmitShippingInstruction
      extends FluentFloatEventType("Submit Shipping Instruction")
  case DraftTransportDocument
      extends FluentFloatEventType("Draft Transport Document")
  case LoadToVehicle extends FluentFloatEventType("Load to Vehicle")
  case DepartOriginPort extends FluentFloatEventType("Depart Origin Port")
  case IssueTransportDocument
      extends FluentFloatEventType("Issue Transport Document")
  case UpdateEstimatedArrival
      extends FluentFloatEventType("Update Estimated Arrival")
  case ArriveAtDestination extends FluentFloatEventType("Arrive at Destination")
  case IssueArrivalNotice extends FluentFloatEventType("Issue Arrival Notice")
  case UnloadFromVehicle extends FluentFloatEventType("Unload from Vehicle")
  case ClearImportCustomsAndIssueDeliveryOrder
      extends FluentFloatEventType(
        "Clear Import Customs & Issue Delivery Order"
      )
  case DepartTerminalForDelivery
      extends FluentFloatEventType("Depart Terminal for Delivery")
  case UnloadGoods extends FluentFloatEventType("Unload Goods")
  case ReturnEmptyContainer
      extends FluentFloatEventType("Return Empty Container")
  case SurrenderTransportDocument
      extends FluentFloatEventType("Surrender Transport Document")
  case CloseCustomerOrder extends FluentFloatEventType("Close Customer Order")
}


object FluentFloatEventType {
  def fromString(
      raw: String
  ): Either[NormalizationError, FluentFloatEventType] =
    values
      .find(_.raw == raw)
      .toRight(NormalizationError.UnknownEventType(raw))
}
