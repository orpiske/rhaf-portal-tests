#!/usr/bin/env bash
set -euo pipefail

endpoint=${1:-http://127.0.0.1:8779/mcp}
headers=$(mktemp)
session=
request=(curl --silent --show-error --fail --max-time 15
    --header 'Accept: application/json, text/event-stream'
    --header 'Content-Type: application/json')
cleanup() {
    rm -f "$headers"
    if [[ -n $session ]]; then
        "${request[@]}" --request DELETE "$endpoint" >/dev/null
    fi
}
trap cleanup EXIT

init=$("${request[@]}" --dump-header "$headers" --data '{
    "jsonrpc":"2.0","id":1,"method":"initialize","params":{
        "protocolVersion":"2025-03-26","capabilities":{},
        "clientInfo":{"name":"camel-jolokia-smoke","version":"1.0"}
    }}' "$endpoint")
jq -e '.id == 1 and .result.protocolVersion == "2025-03-26"' <<< "$init" >/dev/null
session=$(awk 'tolower($1) == "mcp-session-id:" {sub(/\r$/, "", $2); print $2}' "$headers")
if [[ -z $session ]]; then
    echo "Missing MCP session ID" >&2
    exit 1
fi
request+=(--header "Mcp-Session-Id: $session" --header 'Mcp-Protocol-Version: 2025-03-26')
"${request[@]}" --data '{"jsonrpc":"2.0","method":"notifications/initialized"}' "$endpoint" >/dev/null

route=$("${request[@]}" --data '{
    "jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"listMBeans","arguments":{}}
}' "$endpoint" | jq -er '
    if .id != 2 or .error or .result.isError then error("listMBeans failed") else . end |
    first(.result.content[] | .text | select(startswith("org.apache.camel:") and test("[:,]type=routes(,|$)")))
        // error("No Camel route MBean found")
')
read_request=$(jq -nc --arg route "$route" '{
    jsonrpc:"2.0", id:3, method:"tools/call",
    params:{name:"readMBeanAttribute", arguments:{mbean:$route, attribute:"State"}}
}')
"${request[@]}" --data "$read_request" "$endpoint" | jq -e '
    .id == 3 and (.result.isError != true) and any(.result.content[]; .text == "Started")
' >/dev/null
printf '%s is Started\n' "$route"
