from datetime import datetime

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
    ReferenceType,
    ModeOfTransport,
)

from normalizers.dynamodb.client import DynamoDBClient

import logging
import sys

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s",
    stream=sys.stdout,
)
logger = logging.getLogger(__name__)


class FluentFloatNormalizer:
    def __init__(self, dynamodb: DynamoDBClient):
        self.dynamodb = dynamodb

    def normalize(self, raw_event: dict) -> list[EventEnvelope]:
        logger.info("enter normalize")

        events_to_send = []
        if raw_event["type"] == "Register Customer Order":
            logger.info("Register Customer Order")
            events_to_send += self._register_customer_order(raw_event)
        elif raw_event["type"] == "Create Booking Request":
            events_to_send += self._create_booking_request(raw_event)
        elif raw_event["type"] == "Confirm Booking & Vehicles":
            events_to_send += self._confirm_booking_and_vehicles(raw_event)
        return events_to_send

    def _default_envelope(self, event: dict, **kwargs):
        return EventEnvelope(
            event_id=f"EVT{event['id']}",
            event_date_time=datetime.strptime(event["time"], "%Y-%m-%dT%H:%M:%S.%fZ"),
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
        logger.info(" _register_customer_order")
        envelope = self._default_envelope(event)
        order_id = self._extract_id_from_relationships(event, "co")
        logger.info("ASD upsert")
        self.dynamodb.upsert_customer_order(order_id)
        # TODO: find classifier ACT/EST etc.
        shipment_event = ShipmentEvent(
            event_classifier=EventClassifier.EVENT_CLASSIFIER_ACT,
            shipment_event_type=ShipmentEventType.SHIPMENT_EVENT_TYPE_RECE,
            document_type=DocumentType.DOCUMENT_TYPE_CBR,
            document_id=order_id,
            references=[
                Reference(
                    reference_type=ReferenceType.REFERENCE_TYPE_PO,
                    reference_value=order_id,
                )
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
                Reference(
                    reference_type=ReferenceType.REFERENCE_TYPE_PO,
                    reference_value=order_id,
                )
            ],
        )
        envelope = self._default_envelope(event, shipment_event=shipment_event)
        return [envelope]

    def _confirm_booking_and_vehicles(self, event: dict):
        reference_id = self._extract_id_from_relationships(event, "td")
        order_id = self._mock_fetch_ref_id("booking request", reference_id)
        po_reference = Reference(
            reference_type=ReferenceType.REFERENCE_TYPE_PO, reference_value=order_id
        )
        ff_reference = Reference(
            reference_type=ReferenceType.REFERENCE_TYPE_FF, reference_value=reference_id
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
