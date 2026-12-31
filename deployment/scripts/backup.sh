#!/usr/bin/env bash
# Dumps every service database and keeps the last 7 days.
# The backups stay on the same server, so copy them elsewhere regularly.
set -euo pipefail
cd "$(dirname "$0")/.."

root="${BACKUP_DIR:-$HOME/backups}"
dir="$root/$(date +%Y-%m-%d_%H%M%S)"
umask 077
mkdir -p "$dir"

for name in users products inventory orders payments shipping notifications rental; do
  docker compose exec -T postgres pg_dump -U postgres -Fc "devansh_$name" </dev/null >"$dir/devansh_$name.dump"
done
(cd "$dir" && sha256sum ./*.dump >SHA256SUMS.txt)

find "$root" -mindepth 1 -maxdepth 1 -type d -name '20??-??-??_*' -mtime +6 -exec rm -rf {} +
echo "Backup written to $dir"
