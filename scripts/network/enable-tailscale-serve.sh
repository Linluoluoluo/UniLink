#!/usr/bin/env bash

set -euo pipefail

server_port="${1:-8080}"

if [[ ! "${server_port}" =~ ^[0-9]+$ ]] || ((server_port < 1 || server_port > 65535)); then
  echo "Usage: $0 [server-port]" >&2
  exit 2
fi

for command_name in tailscale curl; do
  if ! command -v "${command_name}" >/dev/null 2>&1; then
    echo "Missing command: ${command_name}" >&2
    exit 1
  fi
done

if ! tailscale ip -4 >/dev/null 2>&1; then
  echo "Tailscale is not connected. Run 'sudo tailscale up' first." >&2
  exit 1
fi

health_url="http://127.0.0.1:${server_port}/api/health"
echo "Checking backend: ${health_url}"
curl --fail --silent --show-error --max-time 5 "${health_url}" >/dev/null

echo "Enabling persistent tailnet-only HTTPS proxy..."
tailscale serve --bg "${server_port}"

echo
tailscale serve status
echo
echo "Use the displayed HTTPS origin plus /api as VITE_API_BASE_URL."
