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


class FluentFloatNormalizer:
    def normalize(self, raw_event: dict) -> list[EventEnvelope]:
        events_to_send = []
        if raw_event["type"] == "Register Customer Order":
            events_to_send += self._register_customer_order(raw_event)
        elif raw_event["type"] == "Create Booking Request":
            events_to_send += self._create_booking_request(raw_event)
        elif raw_event["type"] == "Confirm Booking & Vehicles":
            events_to_send += self._confirm_booking_and_vehicles(raw_event)
        return events_to_send

    def _default_envelope(self, event: dict, **kwargs):
        return EventEnvelope(
            event_id=event["id"],
            event_date_time=event["time"],
            event_created_date_time=datetime.now(),
            **kwargs,
        )

    def _mock_fetch_ref_id(self, reference_name: str, reference: str) -> str:
        """
        This will fetch co2 reference from database
        """
        return "co2"

    def _extract_id_from_relationships(self, event: dict, prefix: str, index: int = 0):
        """
        Refactor somehow
        """
        return [
            r["objectId"]
            for r in event["relationships"]
            if r.get("objectId", "").startswith(prefix)
        ][index]

    def _register_customer_order(self, event: dict) -> list[EventEnvelope]:
        """
        #1 First event in the flow
        """
        envelope = self._default_envelope(event)
        order_id = self._extract_id_from_relationships(event, "co")
        shipment_event = ShipmentEvent(
            event_classifier=EventClassifier.EVENT_CLASSIFIER_ACT,
            shipment_event_type=ShipmentEventType.SHIPMENT_EVENT_TYPE_RECE,
            document_type=DocumentType.DOCUMENT_TYPE_CBR,
            document_id=order_id,
            references=[
                Reference(reference_type=ReferenceType.PO, reference_value=order_id)
            ],
        )
        envelope = self._default_envelope(event, shipment_event=shipment_event)
        return [envelope]

    def _create_booking_request(self, event: dict) -> list[EventEnvelope]:
        """
        #2
        Creates CBR and requests BKG
        Previous event creates Customer Order (ref: 'co2') - td1 should be created in database
        along with relationship with co2
        """
        reference_id = self._extract_id_from_relationships(event, "td")
        order_id = self._extract_id_from_relationships(event, "co")

        shipment_event = ShipmentEvent(
            event_classifier=EventClassifier.EVENT_CLASSIFIER_ACT,
            shipment_event_type=ShipmentEventType.SHIPMENT_EVENT_TYPE_REQS,
            document_type=DocumentType.DOCUMENT_TYPE_CBR,
            document_id=reference_id,
            references=[
                Reference(reference_type=ReferenceType.PO, reference_value=order_id)
            ],
        )
        envelope = self._default_envelope(event, shipment_event=shipment_event)
        return [envelope]

    def _confirm_booking_and_vehicles(self, event: dict):
        reference_id = self._extract_id_from_relationships(event, "td")
        order_id = self._mock_fetch_ref_id("booking request", reference_id)
        po_reference = Reference(
            reference_type=ReferenceType.PO, reference_value=order_id
        )
        ff_reference = Reference(
            reference_type=ReferenceType.FF, reference_value=reference_id
        )
        transport_references = [po_reference, ff_reference]
        shipment_event = ShipmentEvent(
            event_classifier=EventClassifier.EVENT_CLASSIFIER_ACT,
            shipment_event_type=ShipmentEventType.SHIPMENT_EVENT_TYPE_CONF,
            document_type=DocumentType.DOCUMENT_TYPE_CBR,
            document_id=reference_id,
            references=[po_reference],
        )
        shipment_envelope = self._default_envelope(event, shipment_event=shipment_event)
        vehicle_1_id = self._extract_id_from_relationships(event, "vh")
        transport_event_1 = TransportEvent(
            event_classifier=EventClassifier.EVENT_CLASSIFIER_EST,
            transport_event_type=TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
            transport_call=TransportCall(
                transport_call_id=vehicle_1_id,
                mode_of_transport=ModeOfTransport.MODE_OF_TRANSPORT_TRUCK,
            ),
            references=transport_references,
        )
        transport_envelope_1 = self._default_envelope(
            event, transport_event=transport_event_1
        )
        vehicle_2_id = self._extract_id_from_relationships(event, "vh", 1)
        transport_event_2 = TransportEvent(
            event_classifier=EventClassifier.EVENT_CLASSIFIER_EST,
            transport_event_type=TransportEventType.TRANSPORT_EVENT_TYPE_DEPA,
            transport_call=TransportCall(
                transport_call_id=vehicle_2_id,
                mode_of_transport=ModeOfTransport.MODE_OF_TRANSPORT_TRUCK,
            ),
            references=transport_references,
        )
        transport_envelope_2 = self._default_envelope(
            event, transport_event=transport_event_2
        )
        return [shipment_envelope, transport_envelope_1, transport_envelope_2]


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
