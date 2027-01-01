#!/bin/bash
# Runs once, when the data volume is empty.
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" \
  -v app_password="$DB_PASSWORD" -v cdc_password="$DB_CDC_PASSWORD" <<'SQL'
CREATE ROLE order_app LOGIN PASSWORD :'app_password';
CREATE ROLE order_cdc LOGIN REPLICATION PASSWORD :'cdc_password';
CREATE DATABASE orderdb OWNER order_app;
REVOKE CONNECT ON DATABASE orderdb FROM PUBLIC;
GRANT CONNECT ON DATABASE orderdb TO order_cdc;
SQL
