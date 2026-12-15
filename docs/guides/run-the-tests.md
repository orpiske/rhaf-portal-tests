# Run the tests

**You will:** build all modules and run the native Java tests.
**Time:** about 5 minutes. **Needs:** JDK 21, Maven 3.9 or later.

These tests do not need Saci, a model provider, Core or a cluster. To test a
real Core process, see [Run the Core integration tests](run-core-integration-tests.md).

## Steps

1. Run the build from the repository root.

   ```sh
   mvn verify
   ```

   Expected result: `BUILD SUCCESS`.

2. Run a subset of modules. The portal tests start the packaged Quarkus
   fixture JAR, so build that module in the same command.

   ```sh
   mvn verify -pl fixtures/fixture-quarkus-mcp-server,portal-tests
   ```

3. Run one test class.

   ```sh
   mvn verify -Dtest=FixtureProcessTest -Dsurefire.failIfNoSpecifiedTests=false
   ```

## Check that it worked

Surefire writes one report per test class.

| Module | Report directory |
| --- | --- |
| Quarkus fixture | `fixtures/fixture-quarkus-mcp-server/target/surefire-reports/` |
| Portal tests | `portal-tests/target/surefire-reports/` |

Maven prints `Tests run: N, Failures: 0, Errors: 0` for each module.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `Fixture JAR is missing` | You ran only `portal-tests` | Run Maven from the repository root. |
| `No tests were executed` | The `-Dtest` name has no match | Check the class name. Surefire runs `*Test.java`. |
| Files change after the build | Spotless formats during `compile` | Commit the changes. |

See [Troubleshooting](../troubleshooting.md) for more.

## Next

- [Run the Core integration tests](run-core-integration-tests.md)
- [Fix formatting and static analysis findings](fix-formatting-and-static-analysis.md)
- [Add a Core integration test](add-a-core-integration-test.md)
