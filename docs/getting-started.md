# Get started

This tutorial takes about 10 minutes. You will build the repository, run the
tests and call a fixture by hand. You do not need Core, a cluster or Saci.

## Before you start

| Need | Check with | Expected |
| --- | --- | --- |
| JDK 21 | `java -version` | Version 21 or later |
| Maven 3.9 or later | `mvn -version` | Version 3.9 or later |
| `curl` | `curl --version` | Any version |

## Steps

1. Clone the repository and go to its root.

   ```sh
   git clone https://github.com/rhaf-ai/rhaf-portal-tests.git
   cd rhaf-portal-tests
   ```

2. Build the repository and run the native tests.

   ```sh
   mvn verify
   ```

   Expected result: the last lines show `BUILD SUCCESS`. Maven runs the
   fixture tests first and the portal tests second.

3. Start the Quarkus MCP fixture in a terminal. Leave it running.

   ```sh
   java -jar fixtures/fixture-quarkus-mcp-server/target/quarkus-app/quarkus-run.jar
   ```

4. In a second terminal, check that the fixture is ready.

   ```sh
   curl --fail-with-body http://127.0.0.1:8181/health
   ```

   Expected result: the command exits with status 0.

5. Read the fixture's call record. It is empty because nobody called a tool.

   ```sh
   curl --fail-with-body http://127.0.0.1:8181/control/state
   ```

   Expected result: JSON with `"callCount":0`.

6. Stop the fixture with `Ctrl+C` in the first terminal.

## Check that it worked

You built every module and saw the fixture answer on port 8181. The `target/`
directories now hold test reports. For example, open
`fixtures/fixture-quarkus-mcp-server/target/surefire-reports/`.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `release version 21 not supported` | JDK older than 21 | Install JDK 21 and set `JAVA_HOME`. |
| `Address already in use` on step 3 | Port 8181 is busy | Add `-Dquarkus.http.port=8282` and use that port in the next commands. |
| Maven changes source files | Spotless formats code during `compile` | Commit the formatting changes. |

More fixes are in [Troubleshooting](troubleshooting.md).

## Next

Choose the next goal from the [goal index](../README.md#find-your-goal). Common
choices:

- [Run the Core integration tests](guides/run-core-integration-tests.md)
- [Try a fixture with Portal](guides/try-a-fixture-with-portal.md)
- [Add a Core integration test](guides/add-a-core-integration-test.md)
