#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
site_name="$(sed -n 's/^name: *//p' "$repo_root/.ddev/config.yaml" | head -n 1 | tr -d '"' | tr -d "'")"
postgres_container="${POSTGRES_CONTAINER:-ddev-${site_name}-postgres}"
mongo_container="${MONGO_CONTAINER:-ddev-${site_name}-mongo}"
read_env_value() {
  sed -n "s/^$1=//p" "$2" | head -n 1
}

user_db_user="$(read_env_value USER_SERVICE_DATASOURCE_USERNAME "$repo_root/backend/user-service/.env")"
user_db_password="$(read_env_value USER_SERVICE_DATASOURCE_PASSWORD "$repo_root/backend/user-service/.env")"
product_db_user="$(read_env_value PRODUCT_DATASOURCE_USERNAME "$repo_root/backend/product-service/.env")"
product_db_password="$(read_env_value PRODUCT_DATASOURCE_PASSWORD "$repo_root/backend/product-service/.env")"

if [[ -z "$user_db_user" || -z "$user_db_password" || "$user_db_password" == '<SET_ME>' ||
      -z "$product_db_user" || -z "$product_db_password" || "$product_db_password" == '<SET_ME>' ]]; then
  echo "Set service database credentials in backend/user-service/.env and backend/product-service/.env first." >&2
  exit 1
fi

docker exec -i -e "PGPASSWORD=$user_db_password" "$postgres_container" \
  psql -h 127.0.0.1 -v ON_ERROR_STOP=1 -U "$user_db_user" -d user_service \
  < "$repo_root/backend/user-service/src/main/resources/db/migration/V3__seed_additional_demo_sellers.sql"
docker exec -i -e "PGPASSWORD=$product_db_password" "$postgres_container" \
  psql -h 127.0.0.1 -v ON_ERROR_STOP=1 -U "$product_db_user" -d product_service \
  < "$repo_root/backend/product-service/src/main/resources/db/seed/demo_catalog.sql"
docker exec -i "$mongo_container" mongosh --quiet --file /dev/stdin \
  < "$repo_root/backend/product-service/src/main/resources/db/seed/demo_sku_specifications.js"

opensearch_uri="$(read_env_value OPENSEARCH_URI "$repo_root/backend/product-service/.env")"
opensearch_index="$(read_env_value OPENSEARCH_PRODUCT_INDEX "$repo_root/backend/product-service/.env")"
opensearch_uri="${opensearch_uri:-http://127.0.0.1:9200}"
opensearch_index="${opensearch_index:-products-v1}"
documents="$(docker exec -e "PGPASSWORD=$product_db_password" "$postgres_container" \
  psql -h 127.0.0.1 -At -U "$product_db_user" -d product_service -c \
  "SELECT jsonb_build_object('id', id, 'brandId', brand_id, 'categoryId', category_id, 'name', name, 'slug', slug, 'description', description, 'approvalStatus', approval_status, 'active', is_active, 'createdAt', created_at, 'updatedAt', updated_at)::text FROM products WHERE id::text LIKE '51000000-%' ORDER BY id")"
while IFS= read -r document; do
  [[ -z "$document" ]] && continue
  document_id="$(sed -n 's/.*"id": "\([^"]*\)".*/\1/p' <<< "$document")"
  curl -fsS -X PUT -H 'Content-Type: application/json' \
    --data "$document" "$opensearch_uri/$opensearch_index/_doc/$document_id" > /dev/null
done <<< "$documents"
curl -fsS -X POST "$opensearch_uri/$opensearch_index/_refresh" > /dev/null

docker exec -e "PGPASSWORD=$product_db_password" "$postgres_container" \
  psql -h 127.0.0.1 -U "$product_db_user" -d product_service -c \
  "SELECT (SELECT count(*) FROM products WHERE id::text LIKE '51000000-%') AS products, (SELECT count(*) FROM product_listings WHERE id::text LIKE '54000000-%') AS listings, (SELECT count(*) FROM skus WHERE id::text LIKE '55000000-%') AS skus, (SELECT min(sku_count) FROM (SELECT count(s.id) AS sku_count FROM product_listings l LEFT JOIN skus s ON s.listing_id = l.id WHERE l.id::text LIKE '54000000-%' GROUP BY l.id) counts) AS min_skus_per_listing; SELECT listing_status, count(*) FROM product_listings WHERE id::text LIKE '54000000-%' GROUP BY listing_status ORDER BY listing_status;"
docker exec -e "PGPASSWORD=$user_db_password" "$postgres_container" \
  psql -h 127.0.0.1 -U "$user_db_user" -d user_service -c \
  "SELECT u.email, s.id AS seller_id, s.display_name, s.account_status, s.verification_status FROM users u JOIN seller_memberships m ON m.user_id = u.id JOIN seller_profiles s ON s.id = m.seller_id WHERE u.id IN ('30000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000005') ORDER BY u.email;"
docker exec "$mongo_container" mongosh --quiet --eval \
  "const c = db.getSiblingDB('product_service').sku_specifications; printjson({ seededSkuSpecifications: c.countDocuments({_id: /^55000000-/}), withWarranty: c.countDocuments({_id: /^55000000-/, 'attributes.warrantyMonths': {\$exists: true}}) });"
curl -fsS -X POST "$opensearch_uri/$opensearch_index/_count" \
  -H 'Content-Type: application/json' -d '{"query":{"prefix":{"id.keyword":"51000000-"}}}'
echo
echo "Demo catalog seeding and verification completed."
