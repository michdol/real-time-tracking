package normalizer.fluentfloat

import io.circe.parser.parse
import io.circe.Json
import dcsa.tracking.v1.event.*
import java.time.Instant
import munit.FunSuite
import scala.io.Source
import scala.util.Using
import normalizer.{NormalizationError, TimestampUtils}


class FluentFloatNormalizerSuite extends FunSuite {
  /* ====================== TEST DATA ====================== */
  private val fixedInstant = Instant.parse("2025-01-01T00:00:00Z")
  private val normalizer = new FluentFloatNormalizer(now = () => fixedInstant)

  /* ====================== HELPERS ====================== */
  private def loadFixture(path: String): String =
    Using.resource(Source.fromResource(path))(_.mkString)

  private def rawRegisterCoEvent: String =
    loadFixture("fixtures/fluentfloat/register_co.json")

  private lazy val createBookingRequestJson: String =
    loadFixture("fixtures/fluentfloat/create_booking_request.json")

  private lazy val confirmBookingJson: String =
    loadFixture("fixtures/fluentfloat/confirm_booking.json")

  private lazy val issueCroJson: String =
    loadFixture("fixtures/fluentfloat/issue_cro.json")

  private lazy val pickEmptyContainerJson: String =
    loadFixture("fixtures/fluentfloat/pick_empty_container.json")

  private lazy val collectGoodsJson: String =
    loadFixture("fixtures/fluentfloat/collect_goods.json")

  private lazy val driveToTerminalJson: String =
    loadFixture("fixtures/fluentfloat/drive_to_terminal.json")

  private lazy val weighContainerSubmitVgmJson: String =
    loadFixture("fixtures/fluentfloat/weigh_container_submit_vgm.json")

  private lazy val gateInFullAtTerminalJson: String =
    loadFixture("fixtures/fluentfloat/gate_in_full_at_terminal.json")

  private lazy val clearExportCustomsJson: String =
    loadFixture("fixtures/fluentfloat/clear_export_customs.json")

  private lazy val submitShippingInstructionJson: String =
    loadFixture("fixtures/fluentfloat/submit_shipping_instructions.json")

  private lazy val draftTransportDocumentJson: String =
    loadFixture("fixtures/fluentfloat/draft_transport_document.json")

  private lazy val loadToVehicleJson: String =
    loadFixture("fixtures/fluentfloat/load_to_vehicle.json")

  private lazy val departOriginPortJson: String =
    loadFixture("fixtures/fluentfloat/depart_origin_port.json")

  private lazy val issueTransportDocumentJson: String =
    loadFixture("fixtures/fluentfloat/issue_transport_document.json")

  private lazy val updateEstimatedArrivalJson: String =
    loadFixture("fixtures/fluentfloat/update_estimated_arrival.json")

  private lazy val arriveAtDestinationJson: String =
    loadFixture("fixtures/fluentfloat/arrive_at_destination.json")

  private lazy val issueArrivalNoticeJson: String =
    loadFixture("fixtures/fluentfloat/issue_arrival_notice.json")

  private lazy val unloadFromVehicleJson: String =
    loadFixture("fixtures/fluentfloat/unload_from_vehicle.json")

  private lazy val clearImportCustomsIssueDeliveryOrderJson: String =
    loadFixture(
      "fixtures/fluentfloat/clear_import_customs_issue_delivery_order.json"
    )

  private lazy val departTerminalForDeliveryJson: String =
    loadFixture("fixtures/fluentfloat/depart_terminal_for_delivery.json")

  private lazy val unloadGoodsJson: String =
    loadFixture("fixtures/fluentfloat/unload_goods.json")

  private lazy val returnEmptyContainerJson: String =
    loadFixture("fixtures/fluentfloat/return_empty_container.json")

  private lazy val surrenderTransportDocumentJson: String =
    loadFixture("fixtures/fluentfloat/surrender_transport_document.json")

  private lazy val closeCustomerOrderJson: String =
    loadFixture("fixtures/fluentfloat/close_customer_order.json")

  /** Parses a raw JSON string, replaces a top-level field with a new JSON
    * value, and returns the serialized JSON string.
    *
    * Fails the test immediately if `raw` is not valid JSON.
    *
    * @param raw
    *   the original JSON string (e.g., loaded from a test fixture)
    * @param field
    *   the top-level JSON key to overwrite
    * @param value
    *   the new Circe `Json` value to set (e.g., `Json.arr()`,
    *   `Json.fromString(...)`)
    * @return
    *   the updated, compact JSON string
    */
  private def withJsonField(raw: String, field: String, value: Json): String =
    parse(raw).toOption
      .flatMap(_.hcursor.downField(field).set(value).top)
      .map(_.noSpaces)
      .getOrElse(fail(s"Failed to set field '$field' on fixture JSON"))

  /* ====================== TEST ====================== */

  private val baseCustomerOrderEnvelope = EventEnvelope(
    eventId = "ff:reg_co2:shipment:co2",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-22T18:33:30.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_RECE,
      documentType = DocumentType.DOCUMENT_TYPE_CBR,
      documentId = Some("co2"),
      references = Seq(Reference(ReferenceType.REFERENCE_TYPE_PO, "co2"))
    )
  )

  test(
    "normalize[Register Customer Order] correctly normalizes"
  ) {
    val expected = Right(List(baseCustomerOrderEnvelope))
    val result = normalizer.normalize(rawRegisterCoEvent)
    assertEquals(result, expected)
  }

  test(
    "normalize[Register Customer Order] no orderId - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(rawRegisterCoEvent, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("registered CO"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  test(
    "normalize[Register Customer Order] unrecognized event type - UnknownEventType"
  ) {
    val unknownTypeJson =
      withJsonField(
        rawRegisterCoEvent,
        "type",
        Json.fromString("Unknown Event")
      )
    val expected = Left(NormalizationError.UnknownEventType("Unknown Event"))

    assertEquals(normalizer.normalize(unknownTypeJson), expected)
  }

  test(
    "normalize[Register Customer Order] invalid json - InvalidJson"
  ) {
    val result = normalizer.normalize("{bad")
    assert(result.swap.exists(_.isInstanceOf[NormalizationError.InvalidJson]))
  }

  test(
    "normalize[Register Customer Order] invalid timestamp - InvalidJson"
  ) {
    val badTimeJson =
      withJsonField(
        rawRegisterCoEvent,
        "time",
        Json.fromString("not-a-timestamp")
      )
    val result = normalizer.normalize(badTimeJson)

    assert(result.swap.exists(_.isInstanceOf[NormalizationError.InvalidJson]))
  }

  private val baseBookingRequestEnvelope = EventEnvelope(
    eventId = "ff:req_bkg_td1:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-23T08:22:17.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_REQS,
      documentType = DocumentType.DOCUMENT_TYPE_CBR,
      documentId = Some("td1"),
      references = Seq(
        Reference(
          referenceType = ReferenceType.REFERENCE_TYPE_PO,
          referenceValue = "co2"
        )
      )
    )
  )

  test("normalize[Create Booking Request] correctly normalizes") {
    val result = normalizer.normalize(createBookingRequestJson)
    assertEquals(result, Right(List(baseBookingRequestEnvelope)))
  }

  private val baseConfirmedBookingEnvelope = EventEnvelope(
    eventId = "ff:conf_bkg_td1:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-23T10:05:16.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_CONF,
      documentType = DocumentType.DOCUMENT_TYPE_BKG,
      documentId = Some("td1")
    )
  )

  private val expectedVh1DepartureEnvelope = EventEnvelope(
    eventId = "ff:conf_bkg_td1:transport:vh1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-30T09:00:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withTransportEvent(
    TransportEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_EST,
      transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
      transportCall = Some(
        TransportCall(
          transportCallId = "vh1",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      ),
      documentReferences = Seq(
        DocumentReference(DocumentType.DOCUMENT_TYPE_BKG, "td1")
      )
    )
  )

  private val expectedVh4DepartureEnvelope = EventEnvelope(
    eventId = "ff:conf_bkg_td1:transport:vh4",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-09T09:00:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withTransportEvent(
    TransportEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_EST,
      transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
      transportCall = Some(
        TransportCall(
          transportCallId = "vh4",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      ),
      documentReferences = Seq(
        DocumentReference(DocumentType.DOCUMENT_TYPE_BKG, "td1")
      )
    )
  )

  test(
    "normalize[Confirm Booking & Vehicles] correctly normalizes"
  ) {
    val result = normalizer.normalize(confirmBookingJson)
    val expected = List(
      baseConfirmedBookingEnvelope,
      expectedVh1DepartureEnvelope,
      expectedVh4DepartureEnvelope
    )

    assertEquals(result, Right(expected))
  }

  test(
    "normalize[Confirm Booking & Vehicles] no vehicles - MissingField returned"
  ) {
    val onlyClassifierAttr = Json.arr(
      Json.obj(
        "name" -> Json.fromString("Status"),
        "value" -> Json.fromString("confirmed")
      ),
      Json.obj(
        "name" -> Json.fromString("Classifier"),
        "value" -> Json.fromString("ACTUAL")
      )
    )
    val onlyBookingRel = Json.arr(
      Json.obj(
        "objectId" -> Json.fromString("td1"),
        "qualifier" -> Json.fromString("BKG confirmed")
      )
    )

    val noVehiclesJson =
      withJsonField(
        withJsonField(confirmBookingJson, "attributes", onlyClassifierAttr),
        "relationships",
        onlyBookingRel
      )

    assertEquals(
      normalizer.normalize(noVehiclesJson),
      Left(NormalizationError.MissingField("VH booked"))
    )
  }

  private val baseIssueCroEnvelope = EventEnvelope(
    eventId = "ff:issue_cro_td1:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-23T13:22:08.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_ISSU,
      documentType = DocumentType.DOCUMENT_TYPE_CRO,
      documentId = Some("td1"),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr1"),
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr2"),
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr3"),
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr4"),
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr5")
      )
    )
  )

  test(
    "normalize[Issue Container Release Order] maps CRO shipment and all 5 container references"
  ) {
    val result = normalizer.normalize(issueCroJson)
    assertEquals(result, Right(List(baseIssueCroEnvelope)))
  }

  test(
    "normalize[Issue Container Release Order] no containers - returns MissingField"
  ) {
    val onlyTdRel = Json.arr(
      Json.obj(
        "objectId" -> Json.fromString("td1"),
        "qualifier" -> Json.fromString("CRO issued for TD")
      )
    )
    val noContainersJson =
      withJsonField(issueCroJson, "relationships", onlyTdRel)

    assertEquals(
      normalizer.normalize(noContainersJson),
      Left(NormalizationError.MissingField("CR released"))
    )
  }

  private val basePickEmptyContainerEnvelope = EventEnvelope(
    eventId = "ff:pick_cr2:equipment:cr2",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-24T19:02:38.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withEquipmentEvent(
    EquipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_GTOT,
      emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_EMPTY,
      equipmentReference = "cr2",
      transportCall = Some(
        TransportCall(
          transportCallId = "tr1",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_TRUCK
        )
      )
    )
  )

  test(
    "normalize[Pick Up Empty Container] correctly normalizes"
  ) {
    val expected = Right(List(basePickEmptyContainerEnvelope))
    val result = normalizer.normalize(pickEmptyContainerJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Pick Up Empty Container] missing container relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(pickEmptyContainerJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("CR picked"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseCollectGoodsEnvelope = EventEnvelope(
    eventId = "ff:collect_cr2:equipment:cr2",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-25T08:00:26.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withEquipmentEvent(
    EquipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_STUF,
      emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_LADEN,
      equipmentReference = "cr2",
      transportCall = None
    )
  )

  test(
    "normalize[Collect Goods] correctly normalizes"
  ) {
    val expected = Right(List(baseCollectGoodsEnvelope))
    val result = normalizer.normalize(collectGoodsJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Collect Goods] missing container relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(collectGoodsJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("CR loaded with HU"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseDriveToTerminalEnvelope = EventEnvelope(
    eventId = "ff:drive_cr2:transport:tr1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-25T08:30:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withTransportEvent(
    TransportEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
      transportCall = Some(
        TransportCall(
          transportCallId = "tr1",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_TRUCK
        )
      ),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr2")
      )
    )
  )

  test(
    "normalize[Drive to Terminal] correctly normalizes"
  ) {
    val expected = Right(List(baseDriveToTerminalEnvelope))
    val result = normalizer.normalize(driveToTerminalJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Drive to Terminal] missing truck relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(driveToTerminalJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("TR driving CR"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseWeighContainerSubmitVgmEnvelope = EventEnvelope(
    eventId = "ff:vgm_cr2:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-25T08:41:35.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_SUBM,
      documentType = DocumentType.DOCUMENT_TYPE_VGM,
      documentId = Some("td1"),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr2")
      )
    )
  )

  test(
    "normalize[Weigh Container & Submit VGM] correctly normalizes"
  ) {
    val expected = Right(List(baseWeighContainerSubmitVgmEnvelope))
    val result = normalizer.normalize(weighContainerSubmitVgmJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Weigh Container & Submit VGM] missing transport document relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(weighContainerSubmitVgmJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("VGM submitted for TD"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseGateInFullAtTerminalEnvelope = EventEnvelope(
    eventId = "ff:gatein_cr2:equipment:cr2",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-25T09:05:12.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withEquipmentEvent(
    EquipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_GTIN,
      emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_LADEN,
      equipmentReference = "cr2",
      transportCall = Some(
        TransportCall(
          transportCallId = "tr1",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_TRUCK
        )
      )
    )
  )

  test(
    "normalize[Gate In Full at Terminal] correctly normalizes"
  ) {
    val expected = Right(List(baseGateInFullAtTerminalEnvelope))
    val result = normalizer.normalize(gateInFullAtTerminalJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Gate In Full at Terminal] missing container relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(gateInFullAtTerminalJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("CR gated in full"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseClearExportCustomsEnvelope = EventEnvelope(
    eventId = "ff:exp_customs_cr2:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-26T14:20:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_RELS,
      documentType = DocumentType.DOCUMENT_TYPE_CUC,
      documentId = Some("td1"),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr2")
      )
    )
  )

  test(
    "normalize[Clear Export Customs] correctly normalizes"
  ) {
    val expected = Right(List(baseClearExportCustomsEnvelope))
    val result = normalizer.normalize(clearExportCustomsJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Clear Export Customs] missing transport document relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(clearExportCustomsJson, "relationships", Json.arr())
    val expected =
      Left(NormalizationError.MissingField("TD export customs cleared"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseSubmitShippingInstructionEnvelope = EventEnvelope(
    eventId = "ff:subm_shi_td1:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-27T11:15:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_SUBM,
      documentType = DocumentType.DOCUMENT_TYPE_SHI,
      documentId = Some("td1"),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_PO, "co2")
      )
    )
  )

  test(
    "normalize[Submit Shipping Instruction] correctly normalizes"
  ) {
    val expected = Right(List(baseSubmitShippingInstructionEnvelope))
    val result = normalizer.normalize(submitShippingInstructionJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Submit Shipping Instruction] missing transport document relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(submitShippingInstructionJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("SHI submitted for TD"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseDraftTransportDocumentEnvelope = EventEnvelope(
    eventId = "ff:drft_trd_td1:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-28T16:40:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_DRFT,
      documentType = DocumentType.DOCUMENT_TYPE_TRD,
      documentId = Some("td1")
    )
  )

  test(
    "normalize[Draft Transport Document] correctly normalizes"
  ) {
    val expected = Right(List(baseDraftTransportDocumentEnvelope))
    val result = normalizer.normalize(draftTransportDocumentJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Draft Transport Document] missing transport document relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(draftTransportDocumentJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("draft TRD created"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseLoadToVehicleEnvelope = EventEnvelope(
    eventId = "ff:load_cr2_vh1:equipment:cr2",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-30T08:45:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withEquipmentEvent(
    EquipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_LOAD,
      emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_LADEN,
      equipmentReference = "cr2",
      transportCall = Some(
        TransportCall(
          transportCallId = "vh1",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      )
    )
  )

  test(
    "normalize[Load to Vehicle] correctly normalizes"
  ) {
    val expected = Right(List(baseLoadToVehicleEnvelope))
    val result = normalizer.normalize(loadToVehicleJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Load to Vehicle] missing container relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(loadToVehicleJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("CR loaded to VH"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseDepartOriginPortEnvelope = EventEnvelope(
    eventId = "ff:depart_vh1:transport:vh1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-30T09:00:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withTransportEvent(
    TransportEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
      transportCall = Some(
        TransportCall(
          transportCallId = "vh1",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      ),
      documentReferences = Seq(
        DocumentReference(DocumentType.DOCUMENT_TYPE_TRD, "td1")
      ),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr2"),
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr3")
      )
    )
  )

  test(
    "normalize[Depart Origin Port] correctly normalizes"
  ) {
    val expected = Right(List(baseDepartOriginPortEnvelope))
    val result = normalizer.normalize(departOriginPortJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Depart Origin Port] missing vessel relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(departOriginPortJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("VH departed"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseIssueTransportDocumentEnvelope = EventEnvelope(
    eventId = "ff:issu_trd_td1:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-05-30T14:30:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_ISSU,
      documentType = DocumentType.DOCUMENT_TYPE_TRD,
      documentId = Some("td1"),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_PO, "co2")
      )
    )
  )

  test(
    "normalize[Issue Transport Document] correctly normalizes"
  ) {
    val expected = Right(List(baseIssueTransportDocumentEnvelope))
    val result = normalizer.normalize(issueTransportDocumentJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Issue Transport Document] missing transport document relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(issueTransportDocumentJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("final TRD issued"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseUpdateEstimatedArrivalEnvelope = EventEnvelope(
    eventId = "ff:est_arri_vh1_1:transport:vh1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-14T08:00:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withTransportEvent(
    TransportEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_EST,
      transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_ARRI,
      transportCall = Some(
        TransportCall(
          transportCallId = "vh1",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      ),
      documentReferences = Seq(
        DocumentReference(DocumentType.DOCUMENT_TYPE_TRD, "td1")
      )
    )
  )

  test(
    "normalize[Update Estimated Arrival] correctly normalizes"
  ) {
    val expected = Right(List(baseUpdateEstimatedArrivalEnvelope))
    val result = normalizer.normalize(updateEstimatedArrivalJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Update Estimated Arrival] missing vessel relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(updateEstimatedArrivalJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("VH ETA updated"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseArriveAtDestinationEnvelope = EventEnvelope(
    eventId = "ff:arrive_vh1:transport:vh1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-14T06:30:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withTransportEvent(
    TransportEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      transportEventType = TransportEventType.TRANSPORT_EVENT_TYPE_ARRI,
      transportCall = Some(
        TransportCall(
          transportCallId = "vh1",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      ),
      documentReferences = Seq(
        DocumentReference(DocumentType.DOCUMENT_TYPE_TRD, "td1")
      )
    )
  )

  test(
    "normalize[Arrive at Destination] correctly normalizes"
  ) {
    val expected = Right(List(baseArriveAtDestinationEnvelope))
    val result = normalizer.normalize(arriveAtDestinationJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Arrive at Destination] missing vessel relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(arriveAtDestinationJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("VH arrived"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseIssueArrivalNoticeEnvelope = EventEnvelope(
    eventId = "ff:issu_arn_td1:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-14T08:15:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_ISSU,
      documentType = DocumentType.DOCUMENT_TYPE_ARN,
      documentId = Some("td1"),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_PO, "co2")
      )
    )
  )

  test(
    "normalize[Issue Arrival Notice] correctly normalizes"
  ) {
    val expected = Right(List(baseIssueArrivalNoticeEnvelope))
    val result = normalizer.normalize(issueArrivalNoticeJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Issue Arrival Notice] missing transport document relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(issueArrivalNoticeJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("ARN issued for TD"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseUnloadFromVehicleEnvelope = EventEnvelope(
    eventId = "ff:unload_cr2_vh1:equipment:cr2",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-14T11:15:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withEquipmentEvent(
    EquipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_DISC,
      emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_LADEN,
      equipmentReference = "cr2",
      transportCall = Some(
        TransportCall(
          transportCallId = "vh1",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_VESSEL
        )
      )
    )
  )

  test(
    "normalize[Unload from Vehicle] correctly normalizes"
  ) {
    val expected = Right(List(baseUnloadFromVehicleEnvelope))
    val result = normalizer.normalize(unloadFromVehicleJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Unload from Vehicle] missing container relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(unloadFromVehicleJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("CR unloaded from VH"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseClearImportCustomsIssueDeliveryOrderEnvelope = EventEnvelope(
    eventId = "ff:imp_release_cr2:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-15T09:40:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_RELS,
      documentType = DocumentType.DOCUMENT_TYPE_DEO,
      documentId = Some("td1"),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_EQ, "cr2")
      )
    )
  )

  test(
    "normalize[Clear Import Customs & Issue Delivery Order] correctly normalizes"
  ) {
    val expected = Right(List(baseClearImportCustomsIssueDeliveryOrderEnvelope))
    val result = normalizer.normalize(clearImportCustomsIssueDeliveryOrderJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Clear Import Customs & Issue Delivery Order] missing transport document relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(
        clearImportCustomsIssueDeliveryOrderJson,
        "relationships",
        Json.arr()
      )
    val expected = Left(NormalizationError.MissingField("DEO issued for TD"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseDepartTerminalForDeliveryEnvelope = EventEnvelope(
    eventId = "ff:deliver_gateout_cr2:equipment:cr2",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-15T14:20:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withEquipmentEvent(
    EquipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_GTOT,
      emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_LADEN,
      equipmentReference = "cr2",
      transportCall = Some(
        TransportCall(
          transportCallId = "tr2",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_TRUCK
        )
      )
    )
  )

  test(
    "normalize[Depart Terminal for Delivery] correctly normalizes"
  ) {
    val expected = Right(List(baseDepartTerminalForDeliveryEnvelope))
    val result = normalizer.normalize(departTerminalForDeliveryJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Depart Terminal for Delivery] missing container relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(departTerminalForDeliveryJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("CR gate-out full"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseUnloadGoodsEnvelope = EventEnvelope(
    eventId = "ff:strip_cr2:equipment:cr2",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-16T10:05:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withEquipmentEvent(
    EquipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_STRP,
      emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_EMPTY,
      equipmentReference = "cr2",
      transportCall = None
    )
  )

  test(
    "normalize[Unload Goods] correctly normalizes"
  ) {
    val expected = Right(List(baseUnloadGoodsEnvelope))
    val result = normalizer.normalize(unloadGoodsJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Unload Goods] missing container relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(unloadGoodsJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("CR stripped of HU"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseReturnEmptyContainerEnvelope = EventEnvelope(
    eventId = "ff:return_empty_cr2:equipment:cr2",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-16T15:50:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withEquipmentEvent(
    EquipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      equipmentEventType = EquipmentEventType.EQUIPMENT_EVENT_TYPE_GTIN,
      emptyIndicator = EmptyIndicator.EMPTY_INDICATOR_EMPTY,
      equipmentReference = "cr2",
      transportCall = Some(
        TransportCall(
          transportCallId = "tr2",
          modeOfTransport = ModeOfTransport.MODE_OF_TRANSPORT_TRUCK
        )
      )
    )
  )

  test(
    "normalize[Return Empty Container] correctly normalizes"
  ) {
    val expected = Right(List(baseReturnEmptyContainerEnvelope))
    val result = normalizer.normalize(returnEmptyContainerJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Return Empty Container] missing container relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(returnEmptyContainerJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("CR returned empty"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseSurrenderTransportDocumentEnvelope = EventEnvelope(
    eventId = "ff:surr_trd_td1:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-16T16:15:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_SURR,
      documentType = DocumentType.DOCUMENT_TYPE_TRD,
      documentId = Some("td1"),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_PO, "co2")
      )
    )
  )

  test(
    "normalize[Surrender Transport Document] correctly normalizes"
  ) {
    val expected = Right(List(baseSurrenderTransportDocumentEnvelope))
    val result = normalizer.normalize(surrenderTransportDocumentJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Surrender Transport Document] missing transport document relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(surrenderTransportDocumentJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("TRD surrendered"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }

  private val baseCloseCustomerOrderEnvelope = EventEnvelope(
    eventId = "ff:close_co2_td1:shipment:td1",
    eventDateTime = Some(
      TimestampUtils.toProtoTimestamp(Instant.parse("2023-06-16T17:00:00.000Z"))
    ),
    eventCreatedDateTime = Some(TimestampUtils.toProtoTimestamp(fixedInstant))
  ).withShipmentEvent(
    ShipmentEvent(
      eventClassifier = EventClassifier.EVENT_CLASSIFIER_ACT,
      shipmentEventType = ShipmentEventType.SHIPMENT_EVENT_TYPE_CMPL,
      documentType = DocumentType.DOCUMENT_TYPE_TRD,
      documentId = Some("td1"),
      references = Seq(
        Reference(ReferenceType.REFERENCE_TYPE_PO, "co2")
      )
    )
  )

  test(
    "normalize[Close Customer Order] correctly normalizes"
  ) {
    val expected = Right(List(baseCloseCustomerOrderEnvelope))
    val result = normalizer.normalize(closeCustomerOrderJson)
    assertEquals(result, expected)
  }

  test(
    "normalize[Close Customer Order] missing transport document relationship - MissingField returned"
  ) {
    val noRelationships =
      withJsonField(closeCustomerOrderJson, "relationships", Json.arr())
    val expected = Left(NormalizationError.MissingField("completed TD"))
    val result = normalizer.normalize(noRelationships)

    assertEquals(result, expected)
  }
}
