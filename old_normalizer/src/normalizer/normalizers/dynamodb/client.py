from datetime import datetime, timezone
from enum import StrEnum
from boto3.dynamodb.conditions import Key
# from boto3.dynamodb.table import TableResource

GSI_INDEX_NAME = "GSI1"


class FluentFloatEntity(StrEnum):
    CUSTOMER_ORDER = "CO"
    TRANSPORT_DOCUMENT = "TD"
    CONTAINER = "CR"
    VEHICLE = "VH"
    HANDLING_UNIT = "HU"


class DynamoDBClient:
    def __init__(self, table_name: str, boto3_client):
        self.client = boto3_client
        self.table = self.client.Table(table_name)

    def link_entities(
        self,
        src_type: FluentFloatEntity,
        src_id: str,
        dst_type: FluentFloatEntity,
        dst_id: str,
        qualifier: str = "",
    ):
        self.table.put_item(
            Item={
                "PK": f"{src_type}#{src_id}",
                "SK": f"LINK#{dst_type}#{dst_id}",
                "qualifier": qualifier,
            }
        )

    def get_parents(self, entity_type: FluentFloatEntity, entity_id: str) -> list[str]:
        response = self.table.query(
            IndexName=GSI_INDEX_NAME,
            KeyConditionExpression=Key("SK").eq(f"LINK#{entity_type}#{entity_id}"),
        )
        return [item["PK"] for item in response.get("Items", [])]

    def resolve_dcsa_references(self, container_id: str) -> list[dict[str, str]]:
        """Walks 2 hops up from Container -> Transport Document (FF) -> Customer Order (PO)."""
        refs = []
        # Hop 1: CR#cr2 -> TD#td1
        for td_pk in self.get_parents(FluentFloatEntity.CONTAINER, container_id):
            td_id = td_pk.split("#", 1)[1]
            refs.append({"referenceType": "FF", "referenceValue": td_id})

            # Hop 2: TD#td1 -> CO#co2
            for co_pk in self.get_parents(FluentFloatEntity.TRANSPORT_DOCUMENT, td_id):
                co_id = co_pk.split("#", 1)[1]
                refs.append({"referenceType": "PO", "referenceValue": co_id})

        return refs

    def upsert_customer_order(self, order_id: str, status: str = "registered"):
        """Creates or updates the METADATA item for a Customer Order (e.g., PK='CO#co2', SK='METADATA')."""
        now = datetime.now(timezone.utc).isoformat()

        self.table.update_item(
            Key={
                "PK": f"{FluentFloatEntity.CUSTOMER_ORDER}#{order_id}",
                "SK": "METADATA",
            },
            UpdateExpression=(
                "SET entity_type = :etype, "
                "#st = :status, "
                "updated_at = :now, "
                "created_at = if_not_exists(created_at, :now)"
            ),
            ExpressionAttributeNames={
                "#st": "status",
            },
            ExpressionAttributeValues={
                ":etype": "Customer Order",
                ":status": status,
                ":now": now,
            },
        )

    def get_customer_order(self, order_id: str) -> dict | None:
        """Fetches the METADATA item for CO#co2."""
        resp = self.table.get_item(
            Key={
                "PK": f"{FluentFloatEntity.CUSTOMER_ORDER}#{order_id}",
                "SK": "METADATA",
            }
        )
        return resp.get("Item")
