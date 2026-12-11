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

    /* FluentFloat Event Fixtures (#1–#25):
     *  1. register_customer_order.json                       -> "Register Customer Order"
     *  2. create_booking_request.json                        -> "Create Booking Request"
     *  3. confirm_booking_vehicles.json                      -> "Confirm Booking & Vehicles"
     *  4. issue_container_release_order.json                 -> "Issue Container Release Order"
     *  5. pick_empty_container.json                          -> "Pick Up Empty Container"
     *  6. collect_goods.json                                 -> "Collect Goods"
     *  7. drive_to_terminal.json                             -> "Drive to Terminal"
     *  8. weigh_container_submit_vgm.json                    -> "Weigh Container & Submit VGM"
     *  9. gate_in_full_at_terminal.json                      -> "Gate In Full at Terminal"
     * 10. clear_export_customs.json                          -> "Clear Export Customs"
     * 11. submit_shipping_instruction.json                   -> "Submit Shipping Instruction"
     * 12. draft_transport_document.json                      -> "Draft Transport Document"
     * 13. load_to_vehicle.json                               -> "Load to Vehicle"
     * 14. depart_origin_port.json                            -> "Depart Origin Port"
     * 15. issue_transport_document.json                      -> "Issue Transport Document"
     * 16. update_estimated_arrival.json                      -> "Update Estimated Arrival"
     * 17. arrive_at_destination.json                         -> "Arrive at Destination"
     * 18. issue_arrival_notice.json                          -> "Issue Arrival Notice"
     * 19. unload_from_vehicle.json                           -> "Unload from Vehicle"
     * 20. clear_import_customs_issue_delivery_order.json     -> "Clear Import Customs & Issue Delivery Order"
     * 21. depart_terminal_for_delivery.json                  -> "Depart Terminal for Delivery"
     * 22. unload_goods.json                                  -> "Unload Goods"
     * 23. return_empty_container.json                        -> "Return Empty Container"
     * 24. surrender_transport_document.json                  -> "Surrender Transport Document"
     * 25. close_customer_order.json                          -> "Close Customer Order"
     */
  private def mapEvent(
      event: FluentFloatEvent,
      eventType: FluentFloatEventType
  ): Either[NormalizationError, List[EventEnvelope]] =
    eventType match {
      // 1. register_customer_order.json -> "Register Customer Order"
      case FluentFloatEventType.RegisterCustomerOrder =>
        registerCustomerOrder(event)
      // 2. create_booking_request.json -> "Create Booking Request"
      case FluentFloatEventType.CreateBookingRequest =>
        createBookingRequest(event)
      // 3. confirm_booking_vehicles.json -> "Confirm Booking & Vehicles"
      case FluentFloatEventType.ConfirmBookingAndVehicles =>
        confirmBookingAndVehicles(event)
      // 4. issue_container_release_order.json -> "Issue Container Release Order"
      case FluentFloatEventType.IssueContainerReleaseOrder =>
        issueContainerReleaseOrder(event)
      // 5. pick_empty_container.json -> "Pick Up Empty Container"
      case FluentFloatEventType.PickUpEmptyContainer =>
        pickEmptyContainer(event)
      // 6. collect_goods.json -> "Collect Goods"
      case FluentFloatEventType.CollectGoods =>
        collectGoods(event)
      // 7. drive_to_terminal.json -> "Drive to Terminal"
      case FluentFloatEventType.DriveToTerminal =>
        driveToTerminal(event)
      // 8. weigh_container_submit_vgm.json -> "Weigh Container & Submit VGM"
      case FluentFloatEventType.WeighContainerAndSubmitVGM =>
        weighContainerAndSubmitVgm(event)
      // 9. gate_in_full_at_terminal.json -> "Gate In Full at Terminal"
      case FluentFloatEventType.GateInFullAtTerminal =>
        gateInFullAtTerminal(event)
      // 10. clear_export_customs.json -> "Clear Export Customs"
      case FluentFloatEventType.ClearExportCustoms =>
        clearExportCustoms(event)
      // 11. submit_shipping_instruction.json -> "Submit Shipping Instruction"
      case FluentFloatEventType.SubmitShippingInstruction =>
        submitShippingInstruction(event)
      // 12. draft_transport_document.json -> "Draft Transport Document"
      case FluentFloatEventType.DraftTransportDocument =>
        draftTransportDocument(event)
      // 13. load_to_vehicle.json -> "Load to Vehicle"
      case FluentFloatEventType.LoadToVehicle =>
        loadToVehicle(event)
      // 14. depart_origin_port.json -> "Depart Origin Port"
      case FluentFloatEventType.DepartOriginPort =>
        departOriginPort(event)
      // 15. issue_transport_document.json -> "Issue Transport Document"
      case FluentFloatEventType.IssueTransportDocument =>
        issueTransportDocument(event)
      // 16. update_estimated_arrival.json -> "Update Estimated Arrival"
      case FluentFloatEventType.UpdateEstimatedArrival =>
        updateEstimatedArrival(event)
      // 17. arrive_at_destination.json -> "Arrive at Destination"
      case FluentFloatEventType.ArriveAtDestination =>
        arriveAtDestination(event)
      // 18. issue_arrival_notice.json -> "Issue Arrival Notice"
      case FluentFloatEventType.IssueArrivalNotice =>
        issueArrivalNotice(event)
      // 19. unload_from_vehicle.json -> "Unload from Vehicle"
      case FluentFloatEventType.UnloadFromVehicle =>
        unloadFromVehicle(event)
      // 20. clear_import_customs_issue_delivery_order.json -> "Clear Import Customs & Issue Delivery Order"
      case FluentFloatEventType.ClearImportCustomsAndIssueDeliveryOrder =>
        clearImportCustomsAndIssueDeliveryOrder(event)
      // 21. depart_terminal_for_delivery.json -> "Depart Terminal for Delivery"
      case FluentFloatEventType.DepartTerminalForDelivery =>
        departTerminalForDelivery(event)
      // 22. unload_goods.json -> "Unload Goods"
      case FluentFloatEventType.UnloadGoods =>
        unloadGoods(event)
      // 23. return_empty_container.json -> "Return Empty Container"
      case FluentFloatEventType.ReturnEmptyContainer =>
        returnEmptyContainer(event)
      // 24. surrender_transport_document.json -> "Surrender Transport Document"
      case FluentFloatEventType.SurrenderTransportDocument =>
        surrenderTransportDocument(event)
      // 25. close_customer_order.json -> "Close Customer Order"
      case FluentFloatEventType.CloseCustomerOrder =>
        closeCustomerOrder(event)
    }

  private def defaultEventEnvelope(
      event: FluentFloatEvent,
      payload: EventEnvelope.Payload,
      entityId: String,
      eventTimeOverride: Option[Timestamp] = None
  ): Either[NormalizationError, EventEnvelope] =
    val dcsaEventType = payload match {
      case _: EventEnvelope.Payload.ShipmentEvent  => "shipment"
      case _: EventEnvelope.Payload.EquipmentEvent => "equipment"
      case _: EventEnvelope.Payload.TransportEvent => "transport"
      case EventEnvelope.Payload.Empty             => "unknown"
    }
    // eventId: <source>:<raw_event_id>:<event_type>:<entity_id>
    val eventId = s"ff:${event.id}:$dcsaEventType:$entityId"

    event.eventTime.map { eventTime =>
      EventEnvelope(
        eventId = eventId,
        eventDateTime = Some(eventTimeOverride.getOrElse(eventTime)),
        eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(now())),
        payload = payload
      )
    }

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
        entityId = orderId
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
        entityId = documentId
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
        entityId = documentId
      )

      vehicleIds <- event.requireRelatedIds("VH booked")
      vehicleEnvelopes <- vehicleIds.traverse { vehicleId =>
        val transport = TransportEvent(
          eventClassifier = EventClassifier.EVENT_CLASSIFIER_EST,
          transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
          transportCall = Some(
            TransportCall(
              transportCallId = vehicleId,
              modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
            )
          ),
          documentReferences = Seq(
            DocumentReference(
              documentType = DocumentType.DOCUMENT_TYPE_BKG,
              documentValue = documentId
            )
          )
        )

        for {
          estimatedDeparture <- event.estimatedDeparture(vehicleId)
          defaultEnvelope <- defaultEventEnvelope(
            event = event,
            payload = EventEnvelope.Payload.TransportEvent(transport),
            entityId = vehicleId,
            eventTimeOverride = Some(estimatedDeparture)
          )
        } yield defaultEnvelope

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
        entityId = documentId
      )

    } yield List(envelope)
  }

  private def pickEmptyContainer(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      equipmentReference <- event.requireRelationshipId("CR picked")
      transportCallId <- event.requireRelationshipId("TR picking CR")
      transportCall = Some(
        TransportCall(
          transportCallId = transportCallId,
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_TRUCK
        )
      )

      equipment = EquipmentEvent(
        eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
        equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_GTOT,
        emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_EMPTY,
        equipmentReference = equipmentReference,
        transportCall = transportCall
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.EquipmentEvent(equipment),
        entityId = equipmentReference
      )
    } yield List(envelope)
  }

  private def collectGoods(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      equipmentReference <- event.requireRelationshipId("CR loaded with HU")

      equipment = EquipmentEvent(
        eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
        equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_STUF,
        emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_LADEN,
        equipmentReference = equipmentReference,
        transportCall = None
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.EquipmentEvent(equipment),
        entityId = equipmentReference
      )
    } yield List(envelope)
  }

  private def driveToTerminal(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      transportCallId <- event.requireRelationshipId("TR driving CR")
      equipmentId <- event.requireRelationshipId("CR driven to terminal")

      transportCall = Some(
        TransportCall(
          transportCallId = transportCallId,
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_TRUCK
        )
      )

      transport = TransportEvent(
        eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
        transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
        transportCall = transportCall,
        references = Seq(
          Reference(ReferenceType.REFERENCE_TYPE_EQ, equipmentId)
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.TransportEvent(transport),
        entityId = transportCallId
      )
    } yield List(envelope)
  }

  private def weighContainerAndSubmitVgm(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("VGM submitted for TD")
      equipmentId <- event.requireRelationshipId("VGM submitted for CR")

      shipment = ShipmentEvent(
        eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_SUBM,
        documentType = DocumentType.DOCUMENT_TYPE_VGM,
        documentId = Some(documentId),
        references = Seq(
          Reference(ReferenceType.REFERENCE_TYPE_EQ, equipmentId)
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId
      )
    } yield List(envelope)
  }

  private def gateInFullAtTerminal(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      equipmentReference <- event.requireRelationshipId("CR gated in full")
      transportCallId <- event.requireRelationshipId(
        "TR delivering CR to terminal"
      )

      transportCall = Some(
        TransportCall(
          transportCallId = transportCallId,
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_TRUCK
        )
      )

      equipment = EquipmentEvent(
        eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
        equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_GTIN,
        emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_LADEN,
        equipmentReference = equipmentReference,
        transportCall = transportCall
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.EquipmentEvent(equipment),
        entityId = equipmentReference
      )
    } yield List(envelope)
  }

  private def clearExportCustoms(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("TD export customs cleared")
      equipmentId <- event.requireRelationshipId("CR export customs cleared")

      shipment = ShipmentEvent(
        eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_RELS,
        documentType = DocumentType.DOCUMENT_TYPE_CUC,
        documentId = Some(documentId),
        references = Seq(
          Reference(ReferenceType.REFERENCE_TYPE_EQ, equipmentId)
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId
      )
    } yield List(envelope)
  }

  private def submitShippingInstruction(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("SHI submitted for TD")
      orderId <- event.requireRelationshipId("SHI submitted for CO")

      shipment = ShipmentEvent(
        eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_SUBM,
        documentType = DocumentType.DOCUMENT_TYPE_SHI,
        documentId = Some(documentId),
        references = Seq(
          Reference(ReferenceType.REFERENCE_TYPE_PO, orderId)
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId
      )
    } yield List(envelope)
  }

  private def draftTransportDocument(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("draft TRD created")

      shipment = ShipmentEvent(
        eventClassifier = event.parseClassifier,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_DRFT,
        documentType = DocumentType.DOCUMENT_TYPE_TRD,
        documentId = Some(documentId)
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId
      )
    } yield List(envelope)
  }

  private def loadToVehicle(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      equipmentReference <- event.requireRelationshipId("CR loaded to VH")
      transportCallId <- event.requireRelationshipId("VH loaded with CR")

      transportCall = Some(
        TransportCall(
          transportCallId = transportCallId,
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      )

      equipment = EquipmentEvent(
        eventClassifier = event.parseClassifier,
        equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_LOAD,
        emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_LADEN,
        equipmentReference = equipmentReference,
        transportCall = transportCall
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.EquipmentEvent(equipment),
        entityId = equipmentReference
      )
    } yield List(envelope)
  }

  private def departOriginPort(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      transportCallId <- event.requireRelationshipId("VH departed")
      documentId <- event.requireRelationshipId("TD with CR departure")
      equipmentIds <- event.requireRelatedIds("CR departed")

      transportCall = Some(
        TransportCall(
          transportCallId = transportCallId,
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      )

      transport = TransportEvent(
        eventClassifier = event.parseClassifier,
        transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
        transportCall = transportCall,
        documentReferences = Seq(
          DocumentReference(
            documentType = DocumentType.DOCUMENT_TYPE_TRD,
            documentValue = documentId
          )
        ),
        references = equipmentIds
          .map(crId => Reference(ReferenceType.REFERENCE_TYPE_EQ, crId))
          .toList
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.TransportEvent(transport),
        entityId = transportCallId
      )
    } yield List(envelope)
  }

  private def issueTransportDocument(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("final TRD issued")
      orderId <- event.requireRelationshipId("final TRD for CO")

      shipment = ShipmentEvent(
        eventClassifier = event.parseClassifier,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_ISSU,
        documentType = DocumentType.DOCUMENT_TYPE_TRD,
        documentId = Some(documentId),
        references = Seq(
          Reference(ReferenceType.REFERENCE_TYPE_PO, orderId)
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId
      )
    } yield List(envelope)
  }

  private def updateEstimatedArrival(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      transportCallId <- event.requireRelationshipId("VH ETA updated")
      documentId <- event.requireRelationshipId("TD ETA updated")

      transportCall = Some(
        TransportCall(
          transportCallId = transportCallId,
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      )

      transport = TransportEvent(
        eventClassifier = event.parseClassifier,
        transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_ARRI,
        transportCall = transportCall,
        documentReferences = Seq(
          DocumentReference(
            documentType = DocumentType.DOCUMENT_TYPE_TRD,
            documentValue = documentId
          )
        )
      )

      updatedArrival <- event.estimatedArrival
      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.TransportEvent(transport),
        entityId = transportCallId,
        eventTimeOverride = Some(updatedArrival)
      )
    } yield List(envelope)
  }

  private def arriveAtDestination(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      transportCallId <- event.requireRelationshipId("VH arrived")
      documentId <- event.requireRelationshipId("TD on arrived VH")
      arrivalTime <- event.arrival

      transportCall = Some(
        TransportCall(
          transportCallId = transportCallId,
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      )

      transport = TransportEvent(
        eventClassifier = event.parseClassifier,
        transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_ARRI,
        transportCall = transportCall,
        documentReferences = Seq(
          DocumentReference(
            documentType = DocumentType.DOCUMENT_TYPE_TRD,
            documentValue = documentId
          )
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.TransportEvent(transport),
        entityId = transportCallId,
        eventTimeOverride = Some(arrivalTime)
      )
    } yield List(envelope)
  }

  private def issueArrivalNotice(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("ARN issued for TD")
      orderId <- event.requireRelationshipId("ARN issued for CO")

      shipment = ShipmentEvent(
        eventClassifier = event.parseClassifier,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_ISSU,
        documentType = DocumentType.DOCUMENT_TYPE_ARN,
        documentId = Some(documentId),
        references = Seq(
          Reference(ReferenceType.REFERENCE_TYPE_PO, orderId)
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId
      )
    } yield List(envelope)
  }

  private def unloadFromVehicle(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      equipmentReference <- event.requireRelationshipId("CR unloaded from VH")
      transportCallId <- event.requireRelationshipId("VH unloaded CR")

      transportCall = Some(
        TransportCall(
          transportCallId = transportCallId,
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      )

      equipment = EquipmentEvent(
        eventClassifier = event.parseClassifier,
        equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_DISC,
        emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_LADEN,
        equipmentReference = equipmentReference,
        transportCall = transportCall
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.EquipmentEvent(equipment),
        entityId = equipmentReference
      )
    } yield List(envelope)
  }

  private def clearImportCustomsAndIssueDeliveryOrder(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("DEO issued for TD")
      equipmentId <- event.requireRelationshipId("CR import released")

      shipment = ShipmentEvent(
        eventClassifier = event.parseClassifier,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_RELS,
        documentType = DocumentType.DOCUMENT_TYPE_DEO,
        documentId = Some(documentId),
        references = Seq(
          Reference(ReferenceType.REFERENCE_TYPE_EQ, equipmentId)
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId
      )
    } yield List(envelope)
  }

  private def departTerminalForDelivery(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      equipmentReference <- event.requireRelationshipId("CR gate-out full")
      transportCallId <- event.requireRelationshipId("TR delivering CR")

      transportCall = Some(
        TransportCall(
          transportCallId = transportCallId,
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_TRUCK
        )
      )

      equipment = EquipmentEvent(
        eventClassifier = event.parseClassifier,
        equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_GTOT,
        emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_LADEN,
        equipmentReference = equipmentReference,
        transportCall = transportCall
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.EquipmentEvent(equipment),
        entityId = equipmentReference
      )
    } yield List(envelope)
  }

  private def unloadGoods(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      equipmentReference <- event.requireRelationshipId("CR stripped of HU")

      equipment = EquipmentEvent(
        eventClassifier = event.parseClassifier,
        equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_STRP,
        emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_EMPTY,
        equipmentReference = equipmentReference,
        transportCall = None
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.EquipmentEvent(equipment),
        entityId = equipmentReference
      )
    } yield List(envelope)
  }

  private def returnEmptyContainer(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      equipmentReference <- event.requireRelationshipId("CR returned empty")
      transportCallId <- event.requireRelationshipId("TR returning CR")

      transportCall = Some(
        TransportCall(
          transportCallId = transportCallId,
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_TRUCK
        )
      )

      equipment = EquipmentEvent(
        eventClassifier = event.parseClassifier,
        equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_GTIN,
        emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_EMPTY,
        equipmentReference = equipmentReference,
        transportCall = transportCall
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.EquipmentEvent(equipment),
        entityId = equipmentReference
      )
    } yield List(envelope)
  }

  private def surrenderTransportDocument(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("TRD surrendered")
      orderId <- event.requireRelationshipId("TRD surrendered for CO")

      shipment = ShipmentEvent(
        eventClassifier = event.parseClassifier,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_SURR,
        documentType = DocumentType.DOCUMENT_TYPE_TRD,
        documentId = Some(documentId),
        references = Seq(
          Reference(ReferenceType.REFERENCE_TYPE_PO, orderId)
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId
      )
    } yield List(envelope)
  }

  private def closeCustomerOrder(
      event: FluentFloatEvent
  ): Either[NormalizationError, List[EventEnvelope]] = {
    for {
      documentId <- event.requireRelationshipId("completed TD")
      orderId <- event.requireRelationshipId("closed CO")

      shipment = ShipmentEvent(
        eventClassifier = event.parseClassifier,
        shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_CMPL,
        documentType = DocumentType.DOCUMENT_TYPE_TRD,
        documentId = Some(documentId),
        references = Seq(
          Reference(ReferenceType.REFERENCE_TYPE_PO, orderId)
        )
      )

      envelope <- defaultEventEnvelope(
        event = event,
        payload = EventEnvelope.Payload.ShipmentEvent(shipment),
        entityId = documentId
      )
    } yield List(envelope)
  }
}
