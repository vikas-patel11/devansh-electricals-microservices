#!/usr/bin/env bash
# Restores devansh_*.dump files into the EMPTY service databases and compares row counts.
# Start only the database first:  docker compose up -d --wait postgres
# Usage:  bash deployment/scripts/restore.sh <folder with the dump files>
set -euo pipefail
src="$(cd "${1:?usage: restore.sh <folder with devansh_*.dump files>}" && pwd)"
cd "$(dirname "$0")/.."

names="users products inventory orders payments shipping notifications rental"
pg() { docker compose exec -T postgres "$@"; }

# Checksums written on Windows have CRLF line endings; files not copied over are skipped.
if [ -f "$src/SHA256SUMS.txt" ]; then
  (cd "$src" && tr -d '\r' <SHA256SUMS.txt | sha256sum --check --quiet --ignore-missing)
fi

# Check everything before changing anything.
for name in $names; do
  [ -s "$src/devansh_$name.dump" ] || { echo "Missing $src/devansh_$name.dump"; exit 1; }
  tables=$(pg psql -U postgres -d "devansh_$name" -Atc \
    "select count(*) from information_schema.tables where table_schema='public'" </dev/null)
  if [ "$tables" != "0" ]; then
    echo "devansh_$name already has $tables tables. Refusing to overwrite it."
    exit 1
  fi
done

count_sql="select format('%s.%s=%s', table_schema, table_name,
  (xpath('/row/c/text()', query_to_xml(format('select count(*) as c from %I.%I', table_schema, table_name), false, true, '')))[1]::text)
  from information_schema.tables where table_type='BASE TABLE' and table_schema='public'"

failed=0
printf '%-24s %14s %16s %s\n' Database 'Backup rows' 'Restored rows' Status
for name in $names; do
  db="devansh_$name"
  pg pg_restore -U postgres -d "$db" --no-owner --role="$db" --exit-on-error --single-transaction <"$src/$db.dump"

  expected=$(pg pg_restore -f - <"$src/$db.dump" | tr -d '\r' | awk '
    /^COPY .* FROM stdin;$/ { table = $2; rows = 0; copying = 1; next }
    copying && $0 == "\\." { print table "=" rows; copying = 0; next }
    copying { rows++ }' | sort)
  actual=$(pg psql -U postgres -d "$db" -Atc "$count_sql" </dev/null | sort)

  status=Verified
  if [ "$expected" != "$actual" ]; then status=MISMATCH; failed=1; fi
  printf '%-24s %14s %16s %s\n' "$db" \
    "$(awk -F= '{ s += $2 } END { print s + 0 }' <<<"$expected")" \
    "$(awk -F= '{ s += $2 } END { print s + 0 }' <<<"$actual")" "$status"
done
exit $failed
