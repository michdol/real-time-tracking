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
      eventType <- event.toFluentFloatEventType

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
        issueContainerReleaseOrder(event)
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
      dcsaEventType: String
  ): Either[NormalizationError, EventEnvelope] =
    // eventId: <source>:<raw_event_id>:<event_type>:<entity_id>
    for {
      eventTime <- TimestampUtils.parseIso(event.time)

      createdTime = TimestampUtils.toProtoTimestamp(now())

      envelope = EventEnvelope(
        eventId = s"ff:${event.id}:${dcsaEventType}:${entityId}",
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
        eventClassifier = event.parseClassifier,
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
        dcsaEventType = "shipment"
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
        eventClassifier = event.parseClassifier,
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
        dcsaEventType = "shipment"
      )
    } yield List(envelope)
  }

  private def confirmBookingAndVehicles(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("BKG confirmed")

      shipment = ShipmentEvent(
        eventClassifier = event.parseClassifier,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_CONF,
        documentType = DocumentType.DOCUMENT_TYPE_BKG,
        documentId = Some(documentId)
      )
      shipmentEnvelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId,
        dcsaEventType = "shipment"
      )

      vehicleIds <- event.requireRelatedIds("VH booked")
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
          dcsaEventType = "transport"
        )
        defaultEnvelope
      }
    } yield shipmentEnvelope :: vehicleEnvelopes.toList
  }

  private def issueContainerReleaseOrder(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("CRO issued for TD")
      containerIds <- event.requireRelatedIds("CR released")
      containerReferences = containerIds.toList.map { containerId =>
        Reference(
          referenceType = ReferenceType.REFERENCE_TYPE_EQ,
          referenceValue = containerId
        )
      }

      shipment = ShipmentEvent(
        eventClassifier = event.parseClassifier,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_ISSU,
        documentType = DocumentType.DOCUMENT_TYPE_CRO,
        documentId = Some(documentId),
        references = containerReferences
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId,
        dcsaEventType = "shipment"
      )

    } yield List(envelope)
  }
}
