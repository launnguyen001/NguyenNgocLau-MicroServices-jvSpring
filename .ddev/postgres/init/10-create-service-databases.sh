#!/usr/bin/env bash
set -euo pipefail

create_database_and_role() {
  local username="$1"
  local password="$2"
  local database="$3"

  psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
    --set=role_name="$username" --set=role_password="$password" \
    --set=database_name="$database" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'role_name', :'role_password')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = :'role_name')\gexec
SELECT format('CREATE DATABASE %I OWNER %I', :'database_name', :'role_name')
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = :'database_name')\gexec
SQL
}

create_database_and_role "$USER_SERVICE_DATASOURCE_USERNAME" "$USER_SERVICE_DATASOURCE_PASSWORD" user_service
create_database_and_role "$ADMIN_SERVICE_DATASOURCE_USERNAME" "$ADMIN_SERVICE_DATASOURCE_PASSWORD" admin_service
create_database_and_role "$SHIPPING_SERVICE_DATASOURCE_USERNAME" "$SHIPPING_SERVICE_DATASOURCE_PASSWORD" shipping_service
create_database_and_role "$PRODUCT_DATASOURCE_USERNAME" "$PRODUCT_DATASOURCE_PASSWORD" product_service
