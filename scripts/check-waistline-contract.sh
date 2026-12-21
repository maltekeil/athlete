#!/usr/bin/env bash
# Optional parity check. Neither project needs the other checkout to build or run.
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
sender=${1:-"$root/../waistline-health-connect"}
for name in Waistline.kt FieldQuality.kt; do
    cmp "$root/core/health/src/main/kotlin/malteish/waistline/$name" \
        "$sender/core/src/main/kotlin/malteish/waistline/$name"
done
printf '%s\n' 'Waistline parsing and field encoding match.'
