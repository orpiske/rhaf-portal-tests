# Add a fixture tool

**You will:** add one tool to the Quarkus MCP fixture and test it.
**Time:** about 30 minutes. **Needs:** JDK 21 and Maven.

Keep the catalog small. Add a tool only when a Core test needs it.

## Steps

1. Register the tool in
   [`FixtureTools.register`](../../fixtures/fixture-quarkus-mcp-server/src/main/java/ai/rhaf/portal/fixtures/mcp/FixtureTools.java).
   The existing `read_state` and `set_state` tools use `registerTool(name, description, write)`.
   Give the tool an explicit input schema. Set `additionalProperties` to `false`.

2. Handle the call in `FixtureState.invoke`. Record the call as an observation.
   Respect the `failureMode` and `latencyMillis` settings.

3. Make the tool visible to the catalog filter. `enabledTools` in the control
   settings decides which tools the fixture lists and accepts. Reset must
   restore the default catalog.

4. Add tests next to the existing ones in
   `fixtures/fixture-quarkus-mcp-server/src/test/java/ai/rhaf/portal/fixtures/mcp/`.
   Use `FixtureProtocolTest` and `McpTestClient` as models. Check:
   - discovery lists the tool with its schema
   - a valid call returns the expected result
   - an invalid argument is rejected
   - the observation and effect match `/control/state`
   - reset restores the original state

5. Update the [fixture reference](../reference/fixture-quarkus-mcp-api.md). Add
   the tool to the tool table.

6. Run the checks.

   ```sh
   mvn verify
   mvn spotless:check -pl '!fixtures/fixture-camel-jolokia'
   ```

   Core integration tests that count tools (for example `tools_discovered`)
   can fail after a new default tool. Run
   [the Core integration tests](run-core-integration-tests.md) and update the
   counts when the change is intended.

## Check that it worked

- `mvn verify` passes.
- A manual `tools/list` call shows the new tool.
- `GET /control/state` shows one observation for a call.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| The tool is missing from `tools/list` | It is not in `enabledTools` | Check `state.enabled(name)` and the default catalog. |
| An integer arrives as a string | The client sent the wrong JSON type | Send JSON numbers and booleans. The fixture keeps the original JSON. |

## Next

- [Start the Quarkus fixture](start-the-quarkus-fixture.md)
