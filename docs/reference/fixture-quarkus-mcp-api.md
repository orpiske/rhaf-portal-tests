# Quarkus MCP fixture reference

The Quarkus MCP fixture is a real HTTP MCP server with synthetic state. It
needs no RHAF services, cluster, Saci backend or model provider. A passing
fixture test does not prove RHAF product behavior.

To run it, see [Start the Quarkus MCP fixture](../guides/start-the-quarkus-fixture.md).
For the reasons behind the design, see
[Why fixtures keep their own records](../explanation/why-fixtures-and-observations.md).

## Endpoints

| Method and path | Purpose | Authentication |
| --- | --- | --- |
| `GET /health` | Readiness | Public |
| `POST /mcp` | Streamable HTTP MCP endpoint | Token, if set |
| `GET /control/state` | Call count, observations and effects | Token, if set |
| `GET /control/config` | Read runtime settings | Token, if set |
| `POST /control/config` | Replace runtime settings | Token, if set |
| `POST /control/reset` | Reset state, records and settings | Token, if set |

The default address is `http://127.0.0.1:8181`.

## Startup settings

| Setting | Environment variable | JVM property | Default |
| --- | --- | --- | --- |
| Port | `QUARKUS_HTTP_PORT` | `-Dquarkus.http.port` | `8181` |
| Interface | `QUARKUS_HTTP_HOST` | `-Dquarkus.http.host` | `127.0.0.1` |
| Bearer token | `FIXTURE_AUTH_TOKEN` | `-Dfixture.auth-token` | None. No authentication. |

Authentication is a startup setting. It survives a reset. A missing or wrong
token returns HTTP 401 on `/mcp` and `/control`. Bind the fixture to a trusted
test interface, because the control API can change state and inject failures.

## Tools

| Tool | Arguments | Effect |
| --- | --- | --- |
| `read_state` | `target`: string | Read the target's synthetic state. |
| `set_state` | `target`: string, `value`: integer, `enabled`: boolean, optional `metadata`: object | Set the target's synthetic state. |

The fixture also serves one resource, `fixture://state`, and one prompt,
`fixture_prompt`.

Rules for arguments:

- Each tool has an explicit input schema. Extra properties are not allowed.
- Arguments keep their JSON types. Send integers and booleans as JSON numbers
  and booleans.
- A target has 1 to 128 characters.
- A value is a signed 32-bit integer.
- Reading a target with no state returns `state: null`.
- Do not send real secrets. Observations keep the argument values.
  Authentication headers are not part of observations or results.

## Observations

`GET /control/state` returns the call count, the ordered observations, and the
state effects keyed by target.

```sh
curl --fail-with-body http://127.0.0.1:8181/control/state
```

Each observation has the sequence, tool, target, original JSON arguments and
outcome. Outcomes include `failure_before` and `failure_after`.

| Limit | Value |
| --- | --- |
| Request size | 64 KiB |
| Observations kept | 1,000. More calls return a tool error until reset. |

Calls that authentication or the catalog reject do not reach the tool. They do
not change the count.

## Runtime controls

Read the settings with `GET /control/config`. Replace them with
`POST /control/config`. No restart is needed.

```sh
curl --fail-with-body http://127.0.0.1:8181/control/config \
  -H 'Content-Type: application/json' \
  -d '{"enabledTools":["read_state"],"latencyMillis":0,"failureMode":"none"}'
```

| Setting | Meaning |
| --- | --- |
| `enabledTools` | Tools to list and accept. An empty list removes all tools. |
| `latencyMillis` | Delay for each valid tool call. From 0 to 30,000. |
| `failureMode: "none"` | Normal operation. |
| `failureMode: "before"` | Return a tool error before the synthetic effect. |
| `failureMode: "after"` | Apply the synthetic effect, then return a tool error. |

Notes:

- Mode `after` shows why a failed call must not cause an automatic replay. Use
  the observation count and effects to tell an attempt from a success.
- A catalog change does not send `notifications/tools/list_changed`. List the
  tools again, or refresh the gateway's catalog.
- Settings apply to every call until you replace or reset them. A pending call
  keeps the settings that it got at entry.

## Reset

```sh
curl --fail-with-body -X POST http://127.0.0.1:8181/control/reset
```

Reset restores both tools, zero delay and no injected failure. It clears state,
observations and the count.

- Use one fixture process for each concurrent test run.
- Complete outstanding calls before a reset.
- A reset during a delayed call makes that call return an error. The call
  cannot restore the cleared state.

## Container

| Item | Value |
| --- | --- |
| Port | 8181 |
| State | In memory. A new container starts clean. |
| Published image | `quay.io/rhaf-ai/rhaf-portal-tests-fixture-quarkus-mcp-server` |

## How tests use it

- The fixture's own tests (`FixtureProtocolTest`, `FixtureAuthenticationTest`)
  start real MCP sessions. They check discovery, typed calls, authentication,
  faults, controls and reset.
- `FixtureProcessTest` in `portal-tests` starts the packaged JAR, waits for
  readiness with a limit, connects as an MCP client and stops the process in
  `@AfterAll`. A missing build output fails the test.
- New integration tests use the same order: register the exact fixture URL
  with the gateway, call through the real client path, read `/control/state`,
  and remove registrations before you stop the fixture. Keep the fixture
  revision, settings, assertions and logs with the test evidence.
