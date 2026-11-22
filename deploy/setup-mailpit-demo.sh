#!/usr/bin/env bash
set -euo pipefail

deploy_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
env_file="$deploy_dir/.env.local"

if [[ -e "$env_file" ]]; then
  echo "Existing $env_file was kept."
  exit 0
fi

tail_ip="$(tailscale ip -4 | sed -n '1p')"
if [[ -z "$tail_ip" ]]; then
  echo "Tailscale IPv4 is unavailable." >&2
  exit 1
fi

umask 077
{
  printf 'TAILSCALE_IP=%s\n' "$tail_ip"
  printf 'DEMO_MAILPIT_ENABLED=true\n'
  printf 'MAILPIT_ADMIN_PASSWORD=%s\n' "$(openssl rand -hex 20)"
  for slot in 1 2 3 4; do
    printf 'DEMO_MAILPIT_PASSWORD_%s=%s\n' "$slot" "$(openssl rand -hex 20)"
  done
} > "$env_file"

echo "Created $env_file with private credentials."
