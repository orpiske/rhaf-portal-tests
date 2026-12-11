#!/usr/bin/env bash
set -euo pipefail

endpoint=${1:-http://127.0.0.1:8778/jolokia}
curl --silent --show-error --fail --max-time 15 \
    --header 'Content-Type: application/json' \
    --data '{"type":"read","mbean":"org.apache.camel:type=routes,*","attribute":"State"}' \
    "${endpoint%/}/" |
    jq -er '
        if .status != 200 then error(.error // "Jolokia read failed") else . end |
        first(.value | to_entries[] | select(.value.State == "Started") | .key)
            // error("No started Camel route found")
    '
