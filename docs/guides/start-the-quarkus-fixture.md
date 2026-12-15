# Start the Quarkus MCP fixture

**You will:** run the controlled HTTP MCP server and call its control API.
**Time:** about 5 minutes. **Needs:** JDK 21 and Maven, or Podman.

Use this fixture as a real MCP target for gateway, operator and client tests.
For the full API, see the [fixture reference](../reference/fixture-quarkus-mcp-api.md).

## Start it from the JAR

1. Build the repository.

   ```sh
   mvn verify
   ```

2. Start the fixture. To use another port, add `-Dquarkus.http.port=8282`
   before `-jar`.

   ```sh
   java -jar fixtures/fixture-quarkus-mcp-server/target/quarkus-app/quarkus-run.jar
   ```

   Keep the whole `target/quarkus-app/` directory if you copy the fixture. The
   runner JAR needs the libraries next to it.

3. Check readiness from a second terminal.

   ```sh
   curl --fail-with-body http://127.0.0.1:8181/health
   ```

The MCP endpoint is `http://127.0.0.1:8181/mcp`.

## Start it in a container

1. Build the JAR first with `mvn verify`.
2. Build and run the image from the repository root.

   ```sh
   podman build -f fixtures/fixture-quarkus-mcp-server/Containerfile \
     -t localhost/rhaf-test-mcp-server:local fixtures/fixture-quarkus-mcp-server
   podman run --rm --name rhaf-test-mcp-server -p 127.0.0.1:8181:8181 \
     localhost/rhaf-test-mcp-server:local
   ```

3. Stop it with `podman stop rhaf-test-mcp-server`. A new container starts
   with clean state.

Use the published image instead of a local build:
`quay.io/rhaf-ai/rhaf-portal-tests-fixture-quarkus-mcp-server:latest`.

## Require a bearer token

Set the token before startup. The setting survives a reset.

```sh
export FIXTURE_AUTH_TOKEN=synthetic-test-token
java -jar fixtures/fixture-quarkus-mcp-server/target/quarkus-app/quarkus-run.jar
```

For a container, add `-e FIXTURE_AUTH_TOKEN` to `podman run`. Use only synthetic
tokens. Send the token to `/mcp` and `/control`. `/health` stays public.

```sh
curl --fail-with-body -H "Authorization: Bearer ${FIXTURE_AUTH_TOKEN}" \
  http://127.0.0.1:8181/control/state
```

## Connect an MCP client

For a client that accepts an `mcpServers` setting:

```json
{
  "mcpServers": {
    "rhaf-fixture": {
      "type": "streamable-http",
      "url": "http://127.0.0.1:8181/mcp"
    }
  }
}
```

With authentication on, set the client's bearer header to the synthetic token.
When the gateway is the component under test, test discovery and calls through
the gateway.

## Reset between scenarios

```sh
curl --fail-with-body -X POST http://127.0.0.1:8181/control/reset
```

Reset clears state, call records and runtime settings. Complete outstanding
calls first.

## Check that it worked

`GET /control/state` returns `"callCount":0` on a fresh or reset fixture.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `Address already in use` | Port 8181 is busy | Set `QUARKUS_HTTP_PORT` or `-Dquarkus.http.port`. |
| HTTP 401 | Token is set and the request has none | Send `Authorization: Bearer <token>`. |
| `quarkus-run.jar` is missing | You did not build | Run `mvn verify` from the repository root. |

## Next

- [Inject a fault](../reference/fixture-quarkus-mcp-api.md#runtime-controls)
- [Try a fixture with Portal](try-a-fixture-with-portal.md)
- [Add a fixture tool](add-a-fixture-tool.md)
