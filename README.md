# Connecting Edge to Redpanda cluster

https://docs.redpanda.com/streaming/current/get-started/quick-start/#customize-the-docker-quickstart

Redpanda cluster is run from a bootstrapped docker-compose and Edge FastAPI from separate docker-compose.
To allow Edge connect to the cluster it must be deployed on Redpanda's network.

```
services:
    edge:
        ...
        networks:
          - redpanda-quickstart-multi-broker_redpanda_network

networks:
  redpanda-quickstart-multi-broker_redpanda_network:
    external: true
```

To find network name run:

`docker inspect redpanda-0 --format '{{range $net, $v := .NetworkSettings.Networks}}{{$net}} {{end}}'`


# Tools

## Terraform

`https://developer.hashicorp.com/terraform/tutorials/aws-get-started/install-cli`

## Localstack

In `~/.config/lstk/config.toml` write into mounted volume - keeps resources like DynamoDB table saved
between restarts.

```
[env.expose]
PERSISTENCE = "1"
```

# 30.11.2026

Exposed 4566 on 0.0.0.0 instead of only 127.0.0.1 - internal loopback

```
[[containers]]
port = "4566"    # Host port the emulator will be accessible on
env = ["expose"]

[env.expose]
GATEWAY_LISTEN = "0.0.0.0:4566,0.0.0.0:443"
```

Also attached localstack-aws to k3d-rtt network

`docker network connect k3d-rtt localstack-aws`

`docker inspect -f '{{range $k, $v := .NetworkSettings.Networks}}{{$k}} ({{$v.IPAddress}}){{"\n"}}{{end}}' localstack-aws`

# example curl raw event

```
curl -X POST http://localhost:8000/event   -H "Authorization: Bearer rtt_a948c11c_AFEKCZj0RmjvllWO4GuZbvlhyMwxrArrA03wjAOTH8M"   -H "Content-Type: application/json"   -d '{
    "type": "Register Customer Order",
    "attributes": [
      {"name": "Amount of Goods", "value": 1300},
      {"name": "Classifier", "value": "ACTUAL"}
    ],
    "relationships": [
      {"objectId": "co2", "qualifier": "registered CO"}
    ],
    "id": "reg_co2",
    "time": "2023-05-22T18:33:30.000Z"
  }'
```
