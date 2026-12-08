package normalizer.fluentfloat

import com.google.protobuf.timestamp.Timestamp
import dcsa.tracking.v1.event.*
import io.circe.parser.decode
import java.time.Instant
import normalizer.{NormalizationError, Normalizer, TimestampUtils}


class FluentFloatNormalizer(now: () => Instant = () => Instant.now())
    extends Normalizer {
  def normalize(
      rawPayload: String
  ): Either[NormalizationError, List[EventEnvelope]] =
    for {
      event <- decode[FluentFloatEvent](rawPayload).left.map(err =>
        NormalizationError.InvalidJson(err.getMessage)
      )
      eventType <- FluentFloatEventType.fromString(event.`type`)
      eventTime <- TimestampUtils.parseIso(event.time)

      createdTime = TimestampUtils.toProtoTimestamp(now())

      envelopes <- mapEvent(event, eventType)
    } yield envelopes

  private def mapEvent(
      event: FluentFloatEvent,
      eventType: FluentFloatEventType
  ): Either[NormalizationError, List[EventEnvelope]] =
    eventType match {
      case FluentFloatEventType.RegisterCustomerOrder =>
        registerCustomerOrder(event)
      case FluentFloatEventType.CreateBookingRequest =>
        createBookingRequest(event)
      case FluentFloatEventType.ConfirmBookingAndVehicles =>
        ???
      case FluentFloatEventType.IssueContainerReleaseOrder =>
        ???
      case FluentFloatEventType.PickUpEmptyContainer =>
        ???
      case FluentFloatEventType.CollectGoods =>
        ???
      case FluentFloatEventType.DriveToTerminal =>
        ???
      case FluentFloatEventType.WeighContainerAndSubmitVGM =>
        ???
      case FluentFloatEventType.GateInFullAtTerminal =>
        ???
      case FluentFloatEventType.ClearExportCustoms =>
        ???
      case FluentFloatEventType.SubmitShippingInstruction =>
        ???
      case FluentFloatEventType.DraftTransportDocument =>
        ???
      case FluentFloatEventType.LoadToVehicle =>
        ???
      case FluentFloatEventType.DepartOriginPort =>
        ???
      case FluentFloatEventType.IssueTransportDocument =>
        ???
      case FluentFloatEventType.UpdateEstimatedArrival =>
        ???
      case FluentFloatEventType.ArriveAtDestination =>
        ???
      case FluentFloatEventType.IssueArrivalNotice =>
        ???
      case FluentFloatEventType.UnloadFromVehicle =>
        ???
      case FluentFloatEventType.ClearImportCustomsAndIssueDeliveryOrder =>
        ???
      case FluentFloatEventType.DepartTerminalForDelivery =>
        ???
      case FluentFloatEventType.UnloadGoods =>
        ???
      case FluentFloatEventType.ReturnEmptyContainer =>
        ???
      case FluentFloatEventType.SurrenderTransportDocument =>
        ???
      case FluentFloatEventType.CloseCustomerOrder =>
        ???
    }

  private def defaultEventEnvelope(
      event: FluentFloatEvent,
      payload: EventEnvelope.Payload = EventEnvelope.Payload.Empty,
      entityId: String
  ): Either[NormalizationError, EventEnvelope] =
    // eventId: <source>:<raw_event_id>:<event_type>:<entity_id>
    for {
      eventType <- FluentFloatEventType
        .fromString(event.`type`)
        .map(_.toDCSAEventType)
      eventTime <- TimestampUtils.parseIso(event.time)

      createdTime = TimestampUtils.toProtoTimestamp(now())

      envelope = EventEnvelope(
        eventId = s"ff:${event.id}:${eventType.category}:${entityId}",
        eventDateTime = Some(eventTime),
        eventCreatedDateTime = Some(createdTime),
        payload = payload
      )
    } yield envelope

  private def registerCustomerOrder(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      orderId <- event
        .relationshipIds("registered CO")
        .headOption
        .toRight(NormalizationError.MissingField("registered CO"))

      shipment = ShipmentEvent(
        eventClassifier = parseClassifier(event),
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_RECE,
        documentType = DocumentType.DOCUMENT_TYPE_CBR,
        documentId = Some(orderId),
        references = Seq(
          Reference(
            referenceType = ReferenceType.REFERENCE_TYPE_PO,
            referenceValue = orderId
          )
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = orderId
      )

    } yield List(envelope)
  }

  private def createBookingRequest(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event
        .relationshipIds("created CBR")
        .headOption
        .toRight(NormalizationError.MissingField("created CBR"))

      orderId <- event
        .relationshipIds("CBR created for CO")
        .headOption
        .toRight(NormalizationError.MissingField("CBR created for CO"))

      shipment = ShipmentEvent(
        eventClassifier = parseClassifier(event),
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_REQS,
        documentType = DocumentType.DOCUMENT_TYPE_CBR,
        documentId = Some(documentId),
        references = Seq(
          Reference(
            referenceType = ReferenceType.REFERENCE_TYPE_PO,
            referenceValue = orderId
          )
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId
      )
    } yield List(envelope)
  }

  private def parseClassifier(event: FluentFloatEvent): EventClassifier =
    // TODO: implement remaining
    event.stringAttribute("Classifier") match {
      case Some("ACTUAL")    => EventClassifier.EVENT_CLASSIFIER_ACT
      case Some("PLANNED")   => EventClassifier.EVENT_CLASSIFIER_PLN
      case Some("ESTIMATED") => EventClassifier.EVENT_CLASSIFIER_EST
      case Some("REQUESTED") => EventClassifier.EVENT_CLASSIFIER_REQ
      case _                 => EventClassifier.EVENT_CLASSIFIER_UNSPECIFIED
    }
}
