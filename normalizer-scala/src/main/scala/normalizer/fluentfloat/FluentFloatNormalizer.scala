package normalizer.fluentfloat

import cats.syntax.all.*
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
        confirmBookingAndVehicles(event)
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
      entityId: String,
      eventType: String
  ): Either[NormalizationError, EventEnvelope] =
    // eventId: <source>:<raw_event_id>:<event_type>:<entity_id>
    for {
      eventTime <- TimestampUtils.parseIso(event.time)

      createdTime = TimestampUtils.toProtoTimestamp(now())

      envelope = EventEnvelope(
        eventId = s"ff:${event.id}:${eventType}:${entityId}",
        eventDateTime = Some(eventTime),
        eventCreatedDateTime = Some(createdTime),
        payload = payload
      )
    } yield envelope

  private def registerCustomerOrder(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      orderId <- event.requireRelationshipId("registered CO")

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
        entityId = orderId,
        eventType = "shipment"
      )

    } yield List(envelope)
  }

  private def createBookingRequest(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("created CBR")
      orderId <- event.requireRelationshipId("CBR created for CO")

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
        entityId = documentId,
        eventType = "shipment"
      )
    } yield List(envelope)
  }

  private def confirmBookingAndVehicles(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("BKG confirmed")

      shipment = ShipmentEvent(
        eventClassifier = parseClassifier(event),
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_CONF,
        documentType = DocumentType.DOCUMENT_TYPE_BKG,
        documentId = Some(documentId)
      )
      shipmentEnvelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId,
        eventType = "shipment"
      )

      vehicleIds <- event.requireVehicleIds("VH booked")
      vehicleEnvelopes <- vehicleIds.traverse { vehicleId =>
        val transport = TransportEvent(
          eventClassifier = EventClassifier.EVENT_CLASSIFIER_EST,
          transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
          transportCall = Some(
            TransportCall(
              transportCallId = vehicleId,
              modeOfTransport =
                ModeOfTransport.MODE_OF_TRANSPORT_TRUCK // TODO: is it always truck
            )
          ),
          documentReferences = Seq(
            DocumentReference(
              documentType = DocumentType.DOCUMENT_TYPE_BKG,
              documentValue = documentId
            )
          )
        )
        val defaultEnvelope = defaultEventEnvelope(
          event = event,
          payload = EventEnvelope.Payload.TransportEvent(transport),
          entityId = vehicleId,
          eventType = "transport"
        )
        defaultEnvelope
      }
    } yield shipmentEnvelope :: vehicleEnvelopes.toList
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
