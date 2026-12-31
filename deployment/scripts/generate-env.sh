#!/usr/bin/env bash
# Creates deployment/.env with fresh random secrets. Never overwrites an existing file.
set -euo pipefail
cd "$(dirname "$0")/.."

if [ -f .env ]; then
  echo ".env already exists, left unchanged"
  exit 0
fi

(umask 077 && cp .env.example .env)
for key in JWT_SECRET INTERNAL_API_KEY REDIS_PASSWORD POSTGRES_ADMIN_PASSWORD \
  USERS_DB_PASSWORD PRODUCTS_DB_PASSWORD INVENTORY_DB_PASSWORD ORDERS_DB_PASSWORD \
  PAYMENTS_DB_PASSWORD SHIPPING_DB_PASSWORD NOTIFICATIONS_DB_PASSWORD RENTAL_DB_PASSWORD; do
  sed -i "s/^$key=.*/$key=$(openssl rand -hex 32)/" .env
done
echo ".env created. Fill in SITE_DOMAIN, API_DOMAIN, MAIL_USERNAME and MAIL_PASSWORD."
