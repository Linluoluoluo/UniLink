#!/usr/bin/env bash

set -euo pipefail

if (($# != 1)); then
  echo "Usage: $0 <api-base-url>" >&2
  echo "Example: $0 https://unilink-server.example.ts.net/api" >&2
  exit 2
fi

if ! command -v curl >/dev/null 2>&1; then
  echo "Missing command: curl" >&2
  exit 1
fi

api_base_url="${1%/}"
case "${api_base_url}" in
  http://* | https://*) ;;
  *)
    echo "API base URL must start with http:// or https://" >&2
    exit 2
    ;;
esac

health_url="${api_base_url}/health"
echo "GET ${health_url}"
curl --fail --show-error --silent --max-time 10 "${health_url}"
echo
