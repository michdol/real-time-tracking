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

      envelopes <- mapEvent(event, eventType, eventTime, createdTime)
    } yield envelopes

  private def mapEvent(
      event: FluentFloatEvent,
      eventType: FluentFloatEventType,
      eventTime: Timestamp,
      createdTime: Timestamp
  ): Either[NormalizationError, List[EventEnvelope]] =
    // TODO: implement remaining
    eventType match {
      case FluentFloatEventType.RegisterCustomerOrder =>
        registerCustomerOrder(event, eventTime, createdTime)
      case FluentFloatEventType.CreateBookingRequest =>
        ???
      case _ => ???
    }

  private def registerCustomerOrder(
      event: FluentFloatEvent,
      eventTime: Timestamp,
      createdTime: Timestamp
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

      envelope = EventEnvelope(
        eventId = s"EVT${event.id}",
        eventDateTime = Some(eventTime),
        eventCreatedDateTime = Some(createdTime)
      ).withShipmentEvent(shipment)
    } yield List(envelope)
  }
  private def parseClassifier(event: FluentFloatEvent): EventClassifier =
    // TODO: implement remaining
    event.stringAttribute("Classifier") match {
      case Some("ACTUAL") => EventClassifier.EVENT_CLASSIFIER_ACT
      case _              => EventClassifier.EVENT_CLASSIFIER_UNSPECIFIED
    }
}

/*
{
      "type": "Register Customer Order",
      "attributes": [
        {
          "name": "Amount of Goods",
          "value": 1300
        },
        {
          "name": "Classifier",
          "value": "ACTUAL"
        }
      ],
      "relationships": [
        {
          "objectId": "co2",
          "qualifier": "registered CO"
        }
      ],
      "id": "reg_co2",
      "time": "2023-05-22T18:33:30.000Z"
    }
 * */
