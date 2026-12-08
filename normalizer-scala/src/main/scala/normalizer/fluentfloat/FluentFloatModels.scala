package normalizer.fluentfloat

import cats.data.NonEmptyList
import io.circe.{Decoder, Json}
import normalizer.NormalizationError
import dcsa.tracking.v1.event.{
  EquipmentEventType,
  ShipmentEventType,
  TransportEventType,
  EventClassifier
}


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

  def requireVehicleIds(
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

  def toDCSAEventType: DcsaEventType =
    FluentFloatEventType.toDCSAEventType(this)
}


object FluentFloatEventType {
  def fromString(
      raw: String
  ): Either[NormalizationError, FluentFloatEventType] =
    values
      .find(_.raw == raw)
      .toRight(NormalizationError.UnknownEventType(raw))

  def toDCSAEventType(eventType: FluentFloatEventType): DcsaEventType =
    eventType match {
      // Shipment Events
      case RegisterCustomerOrder | CreateBookingRequest =>
        DcsaEventType.Shipment(ShipmentEventType.SHIPMENT_EVENT_TYPE_RECE)
      case ConfirmBookingAndVehicles =>
        DcsaEventType.Shipment(ShipmentEventType.SHIPMENT_EVENT_TYPE_CONF)
      case IssueContainerReleaseOrder | IssueTransportDocument |
          IssueArrivalNotice | ClearImportCustomsAndIssueDeliveryOrder =>
        DcsaEventType.Shipment(ShipmentEventType.SHIPMENT_EVENT_TYPE_ISSU)
      case WeighContainerAndSubmitVGM | SubmitShippingInstruction =>
        DcsaEventType.Shipment(ShipmentEventType.SHIPMENT_EVENT_TYPE_SUBM)
      case DraftTransportDocument =>
        DcsaEventType.Shipment(ShipmentEventType.SHIPMENT_EVENT_TYPE_DRFT)
      case ClearExportCustoms =>
        DcsaEventType.Shipment(ShipmentEventType.SHIPMENT_EVENT_TYPE_APPR)
      case SurrenderTransportDocument =>
        DcsaEventType.Shipment(ShipmentEventType.SHIPMENT_EVENT_TYPE_SURR)
      case CloseCustomerOrder =>
        DcsaEventType.Shipment(ShipmentEventType.SHIPMENT_EVENT_TYPE_CMPL)

      // Equipment Events
      case PickUpEmptyContainer | CollectGoods =>
        DcsaEventType.Equipment(EquipmentEventType.EQUIPMENT_EVENT_TYPE_PICK)
      case GateInFullAtTerminal =>
        DcsaEventType.Equipment(EquipmentEventType.EQUIPMENT_EVENT_TYPE_GTIN)
      case LoadToVehicle =>
        DcsaEventType.Equipment(EquipmentEventType.EQUIPMENT_EVENT_TYPE_LOAD)
      case UnloadFromVehicle =>
        DcsaEventType.Equipment(EquipmentEventType.EQUIPMENT_EVENT_TYPE_DISC)
      case DepartTerminalForDelivery =>
        DcsaEventType.Equipment(EquipmentEventType.EQUIPMENT_EVENT_TYPE_GTOT)
      case UnloadGoods | ReturnEmptyContainer =>
        DcsaEventType.Equipment(EquipmentEventType.EQUIPMENT_EVENT_TYPE_DROP)

      // Transport Events
      case DriveToTerminal | DepartOriginPort =>
        DcsaEventType.Transport(TransportEventType.TRANSPORT_EVENT_TYPE_DEPA)
      case UpdateEstimatedArrival | ArriveAtDestination =>
        DcsaEventType.Transport(TransportEventType.TRANSPORT_EVENT_TYPE_ARRI)
    }
}


enum DcsaEventType {
  case Shipment(eventType: ShipmentEventType)
  case Equipment(eventType: EquipmentEventType)
  case Transport(eventType: TransportEventType)

  def category: String = this match {
    case Shipment(_)  => "shipment"
    case Equipment(_) => "equipment"
    case Transport(_) => "transport"
  }
}
