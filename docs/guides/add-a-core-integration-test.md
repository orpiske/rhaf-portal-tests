# Add a Core integration test

**You will:** add one `*IT.java` class that runs a scenario against a real Core.
**Time:** about 30 minutes. **Needs:** a working
[Core integration run](run-core-integration-tests.md).

## Rules for the test

- One class tests one behavior. Name it `Core<Behavior>IT`.
- Use explicit setup. Do not hide steps in base classes.
- Do not add retries or polling, except to wait for an asynchronous event.
- Do not catch and swallow exceptions in setup or cleanup.
- A missing build output must fail the test. Do not skip it.
- Use synthetic data only.

## Steps

1. Create `portal-tests/src/test/java/ai/rhaf/portal/tests/Core<Behavior>IT.java`.
   Use [`CoreFailedWriteIT`](../../portal-tests/src/test/java/ai/rhaf/portal/tests/CoreFailedWriteIT.java)
   as the model.

2. Open a `CoreHarness` in a try-with-resources block. The harness stops every
   process when the block ends.

   ```java
   @Timeout(150)
   class CoreExampleIT {

       @Test
       void describesTheBehavior() throws Exception {
           try (var harness = new CoreHarness("example")) {
               URI fixture = harness.startFixture();
               harness.startCore();
               // register, call, assert
           }
       }
   }
   ```

   The argument to `CoreHarness` names the evidence directory.

3. Register the fixture with Core and call a tool through Core.

   ```java
   harness.request("POST", harness.management("/api/v1/forwards"),
       json("{\"name\":\"example\",\"address\":\"%s\"}".formatted(fixture.resolve("/mcp"))));
   URI mcp = harness.mcp("/default/mcp");
   harness.initialize(mcp);
   harness.call(mcp, "read_state", json("{\"target\":\"sample\"}"));
   ```

4. Assert on independent evidence. Read the fixture's records and compare them
   with the response from Core.

   ```java
   JsonNode observed = harness.request("GET", fixture.resolve("/control/state"), null);
   assertEquals(1, observed.path("callCount").asInt());
   ```

5. Save useful JSON with `harness.save("name.json", node)`. The file goes to
   the scenario's evidence directory.

6. Run only your test.

   ```sh
   mvn verify -Pcore-integration -Dit.test=CoreExampleIT \
     -Dcore.binary=/absolute/path/to/rhaf-portal-core \
     -Dcore.openapi=/absolute/path/to/openapi.json
   ```

7. Run the checks that CI runs.

   ```sh
   mvn spotless:check -pl '!fixtures/fixture-camel-jolokia'
   mvn verify -Pstatic-analysis
   ```

## Check that it worked

- The test passes with `-Dit.test=<YourClass>`.
- `portal-tests/target/core-integration/example-*/` holds `core-1.log`,
  `fixture-1.log` and your saved JSON.
- The test fails when you break the behavior. Check this once.

## Useful harness methods

| Method | Use |
| --- | --- |
| `startFixture()` | Start a Quarkus fixture on a free port. Returns its base URI. |
| `startJolokiaFixture()` | Start the Camel Jolokia fixture. Returns its MCP URI. |
| `startCore()`, `restartCore()`, `stopCore()` | Control Core. Restart keeps the same data and ports. |
| `configureCore(yaml)`, `configureCatalog(yaml)` | Write Core settings before start. |
| `seedStoppedRegistry(json)` | Write the registry while Core is stopped. |
| `management(path)`, `mcp(path)` | Build Core URIs. |
| `request(method, uri, body[, status])` | Send a JSON request. Checks the status and content type. |
| `initialize(uri)`, `tools(uri)`, `call(uri, name, args)` | Use MCP through Core. |
| `save(name, json)`, `evidencePath(name)` | Keep evidence files. |
| `coreLog()` | Read the current Core log. |

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `Core is already started` | Called `startCore()` twice | Use `restartCore()`. |
| Test passes alone and fails in the suite | Shared state | Use one harness per test. Do not share ports. |
| `Process exited before shutdown with status N` | Core or a fixture crashed during the test | Open the log file that the message names. |

## Next

- [Fix formatting and static analysis findings](fix-formatting-and-static-analysis.md)
- [Run a Core revision in CI](run-a-core-revision-in-ci.md)
