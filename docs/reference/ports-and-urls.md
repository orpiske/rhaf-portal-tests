# Ports and URLs

| Port | Service | URL | Notes |
| --- | --- | --- | --- |
| 8080 | Portal Core (manual flows) | `http://localhost:8080` | Used in [Try a fixture with Portal](../guides/try-a-fixture-with-portal.md). |
| 8181 | Quarkus MCP fixture | `http://127.0.0.1:8181/mcp` | Also `/health` and `/control/*`. |
| 8778 | Jolokia HTTP API (Camel fixture) | `http://localhost:8778/jolokia/` | Publish it in `podman run`. Not in the Helm Service. |
| 8779 | Jolokia MCP agent (Camel fixture) | `http://localhost:8779/mcp` | Also the Helm Service port. |
| 9991 | Camel health endpoint | `http://localhost:9991/observe/health` | Used by the chart's probes. |

## Core integration tests

The tests do not use fixed ports. `CoreHarness` reserves free ports on
`127.0.0.1` for Core's MCP listener, its management listener and each fixture.
Two test runs can run on one machine.
