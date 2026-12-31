#!/usr/bin/env bash
# One-time preparation of a fresh Ubuntu server: swap, Docker, .env and the nightly backup.
# Run from the cloned repository:  bash deployment/scripts/server-setup.sh
set -euo pipefail
cd "$(dirname "$0")/.."

if ! swapon --show | grep -q /swapfile; then
  sudo fallocate -l 4G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile
  sudo swapon /swapfile
  grep -q '^/swapfile ' /etc/fstab || echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

sudo apt-get update
sudo DEBIAN_FRONTEND=noninteractive apt-get install -y docker.io docker-compose-v2 docker-buildx openssl
sudo systemctl enable --now docker
sudo usermod -aG docker "$USER"

bash scripts/generate-env.sh

# Nightly backup at 02:30 server time.
job="30 2 * * * bash $PWD/scripts/backup.sh >> $HOME/backup.log 2>&1"
( crontab -l 2>/dev/null | grep -v 'scripts/backup.sh' || true; echo "$job" ) | crontab -

echo
echo "Done. Log out and back in (so docker works without sudo), then edit deployment/.env."
