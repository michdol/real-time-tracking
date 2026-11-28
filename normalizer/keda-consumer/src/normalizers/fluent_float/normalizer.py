from datetime import datetime

from dcsa_codes import ReferenceType
from event_schemas.event_pb2 import (
    ShipmentEvent,
    TransportEvent,
    TransportCall,
    EventEnvelope,
    DocumentType,
    EventClassifier,
    ShipmentEventType,
    TransportEventType,
    Reference,
    ModeOfTransport,
)


def normalize(raw_event: dict) -> EventEnvelope:
    payload = None
    if raw_event["type"] == "Register Customer Order":
        payload = _register_customer_order(raw_event)
    elif raw_event["type"] == "Create Booking Request":
        payload = _create_booking_request(raw_event)
    elif raw_event["type"] == "Confirm Booking & Vehicles":
        payload = _confirm_booking_and_vehicles(raw_event)

    event = EventEnvelope(
        event_id=raw_event["id"],
        event_date_time=raw_event["time"],
        event_created_date_time=datetime.now(),
        shipment_event=payload,
    )
    return event


def _register_customer_order(event: dict):
    """
    #1 First event in the flow
    """
    order_id = _extract_id_from_relationships(event, "co")
    shipment_event = ShipmentEvent(
        event_classifier=EventClassifier.EVENT_CLASSIFIER_ACT,
        shipment_event_type=ShipmentEventType.SHIPMENT_EVENT_TYPE_RECE,
        document_type=DocumentType.DOCUMENT_TYPE_CBR,
        document_id=order_id,
        references=[
            Reference(reference_type=ReferenceType.PO, reference_value=order_id)
        ],
    )
    return shipment_event


def _extract_id_from_relationships(event: dict, prefix: str):
    """
    Refactor somehow
    """
    return [
        r["objectId"]
        for r in event["relationships"]
        if r.get("objectId", "").startswith(prefix)
    ][0]


def _create_booking_request(raw_event: dict) -> ShipmentEvent:
    """
    #2
    Creates CBR and requests BKG
    Previous event creates Customer Order (ref: 'co2') - td1 should be created in database
    along with relationship with co2
    """
    reference_id = _extract_id_from_relationships(raw_event, "td")
    order_id = _extract_id_from_relationships(raw_event, "co")

    shipment_event = ShipmentEvent(
        event_classifier=EventClassifier.EVENT_CLASSIFIER_ACT,
        shipment_event_type=ShipmentEventType.SHIPMENT_EVENT_TYPE_REQS,
        document_type=DocumentType.DOCUMENT_TYPE_CBR,
        document_id=reference_id,
        references=[
            Reference(reference_type=ReferenceType.PO, reference_value=order_id)
        ],
    )
    return shipment_event


def _mock_fetch_ref_id(reference_name: str, reference: str) -> str:
    """
    This will fetch co2 reference from database
    """
    return "co2"


def _confirm_booking_and_vehicles(event: dict):
    reference_id = _extract_id_from_relationships(event, "td")
    order_id = _mock_fetch_ref_id("booking request", reference_id)
    shipment_event = ShipmentEvent(
        event_classifier=EventClassifier.EVENT_CLASSIFIER_ACT,
        shipment_event_type=ShipmentEventType.SHIPMENT_EVENT_TYPE_CONF,
        document_type=DocumentType.DOCUMENT_TYPE_CBR,
        document_id=reference_id,
        references=[
            Reference(reference_type=ReferenceType.PO, reference_value=order_id)
        ],
    )
    vehicle_1 = TransportEvent(
        event_classifier=EventClassifier.EVENT_CLASSIFIER_EST,
        transport_event_type=TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
        transport_call=TransportCall(
            mode_of_transport=ModeOfTransport.MODE_OF_TRANSPORT_TRUCK,
        ),
    )


print(
    {
        "type": "Confirm Booking & Vehicles",
        "attributes": [
            {"name": "Status", "value": "confirmed"},
            {"name": "vh1 Estimated Departure", "value": "2023-05-30T09:00:00.000Z"},
            {"name": "vh4 Estimated Departure", "value": "2023-06-09T09:00:00.000Z"},
            {"name": "Classifier", "value": "ACTUAL"},
        ],
        "relationships": [
            {"objectId": "td1", "qualifier": "BKG confirmed"},
            {"objectId": "vh1", "qualifier": "High-Prio VH booked"},
            {"objectId": "vh4", "qualifier": "Regular VH booked"},
        ],
        "id": "conf_bkg_td1",
        "time": "2023-05-23T10:05:16.000Z",
    }
)

print(
    {
        "eventID": "conf_bkg_td1_vh1_depa_est",
        "eventType": "TRANSPORT",
        "eventDateTime": "2023-05-30T09:00:00.000Z",
        "eventCreatedDateTime": "2026-11-28T11:57:00.000Z",
        "eventClassifierCode": "EST",
        "transportEventTypeCode": "DEPA",
        "transportCall": {
            "transportCallID": "vh1",
            "modeOfTransport": "VESSEL",
            "location": {"UNLocationCode": "PLGDN", "facilityTypeCode": "POTE"},
        },
        "references": [
            {"referenceType": "FF", "referenceValue": "td1"},
            {"referenceType": "PO", "referenceValue": "co2"},
        ],
    }
)
