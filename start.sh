#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -n "${INVOICE_PASSWORD:-}" ]]; then export SPRING_SECURITY_USER_PASSWORD="$INVOICE_PASSWORD"; fi
exec java -jar invoice-web/target/pdf_invoice.jar
