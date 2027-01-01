#!/bin/sh
set -eu
: "${DB_CDC_PASSWORD:?}"
# The password must not contain "|", "&", "\" or double quotes.
config=$(sed "s|__DB_CDC_PASSWORD__|$DB_CDC_PASSWORD|" /debezium/order-outbox-connector.json)
curl --fail-with-body --silent --show-error --retry 30 --retry-delay 2 --retry-all-errors \
  -X PUT -H 'Content-Type: application/json' --data "$config" \
  http://kafka-connect:8083/connectors/order-outbox-connector/config
