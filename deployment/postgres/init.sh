# Runs once, when the PostgreSQL volume is empty: one login and one database per service.
# Data is restored into these databases afterwards.
for name in users products inventory orders payments shipping notifications rental; do
  var="$(echo "$name" | tr '[:lower:]' '[:upper:]')_DB_PASSWORD"
  psql -v ON_ERROR_STOP=1 -v db="devansh_$name" -v pw="${!var}" --username postgres <<'SQL'
CREATE ROLE :"db" LOGIN PASSWORD :'pw';
CREATE DATABASE :"db" OWNER :"db" TEMPLATE template0 ENCODING 'UTF8' LOCALE 'en_US.utf8';
SQL
done
