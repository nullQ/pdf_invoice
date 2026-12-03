#!/usr/bin/env bash
# curl + jq. Use HTTPS for remote deployment. Supply password via environment, not source.
set -euo pipefail
: "${INVOICE_PASSWORD:?Set password}"
: "${1:?Usage: api-example.sh file.xlsx [dd.MM.yyyy]}"
base="${BASE_URL:-http://127.0.0.1:8080}"
user="${INVOICE_USER:-invoice}"
jar=$(mktemp); response=$(mktemp); trap 'rm -f "$jar" "$response"' EXIT
csrf=$(curl --fail --silent --show-error -u "$user:$INVOICE_PASSWORD" -c "$jar" "$base/api/csrf")
header=$(jq -er .headerName <<<"$csrf"); token=$(jq -er .token <<<"$csrf")
code=$(curl --silent --show-error -u "$user:$INVOICE_PASSWORD" -b "$jar" -H "$header: $token" -F "file=@$1" -F "serviceDate=${2:-}" -o "$response" -w '%{http_code}' "$base/api/invoices/generate")
cat "$response"; echo
[[ "$code" == 201 ]] || exit 1
id=$(jq -er .id "$response")
mkdir -p pdf
name=$(basename "$1"); name="${name%.*}.pdf"
[[ ! -e "pdf/$name" ]] || { echo 'Output already exists'; exit 1; }
curl --fail --silent --show-error -u "$user:$INVOICE_PASSWORD" -b "$jar" "$base/api/invoices/$id/pdf" -o "pdf/$name.part"
mv -n "pdf/$name.part" "pdf/$name"
