# Maven profiles and properties

## Commands

| Command | Purpose |
| --- | --- |
| `mvn verify` | Build all modules. Run the native tests. |
| `mvn -DskipTests package` | Build without tests. |
| `mvn verify -Pcore-integration -Dcore.binary=... -Dcore.openapi=...` | Run the Core integration tests. |
| `mvn verify -Pstatic-analysis` | Run PMD and SpotBugs. |
| `mvn spotless:check -pl '!fixtures/fixture-camel-jolokia'` | Check formatting. |
| `mvn spotless:apply -pl '!fixtures/fixture-camel-jolokia'` | Format the code. |

## Modules

| Module | Contents |
| --- | --- |
| `fixtures` | Parent of both fixtures |
| `fixtures/fixture-quarkus-mcp-server` | Quarkus MCP fixture and its tests |
| `fixtures/fixture-camel-jolokia` | Camel Jolokia fixture |
| `portal-tests` | JUnit tests and Core integration tests |

Maven builds `fixtures` before `portal-tests`. Run it from the repository root.
The portal tests start the packaged fixture JARs.

## Profiles

| Profile | Adds |
| --- | --- |
| `core-integration` | Generates a Java client from the OpenAPI file. Adds `src/core-integration/java` as a test source. Runs `*IT.java` with Failsafe. |
| `static-analysis` | PMD and SpotBugs. |

## Properties

| Property | Profile | Required | Meaning |
| --- | --- | --- | --- |
| `core.binary` | `core-integration` | Yes | Absolute path to the Core executable. It must be dynamically linked. |
| `core.openapi` | `core-integration` | Yes | Absolute path to Core's `openapi.json`. |
| `it.test` | `core-integration` | No | Failsafe test filter. Example: `-Dit.test=CoreFailedWriteIT`. |
| `test` | Default | No | Surefire test filter. Add `-Dsurefire.failIfNoSpecifiedTests=false` in a multi-module run. |
| `quarkus.http.test-port` | Default | No | Set to `0` to use a random port in fixture tests. CI does this. |

## Test types

| Pattern | Plugin | When it runs | Reports |
| --- | --- | --- | --- |
| `*Test.java` | Surefire | `mvn verify` | `target/surefire-reports/` |
| `*IT.java` | Failsafe | `-Pcore-integration` | `portal-tests/target/failsafe-reports/` |

Both plugins fail when no test runs (`failIfNoTests`).

## Build output

| Path | Contents |
| --- | --- |
| `portal-tests/target/core-integration/` | Logs and JSON evidence for each Core scenario |
| `fixtures/fixture-quarkus-mcp-server/target/quarkus-app/` | Runnable Quarkus fixture |
| `fixtures/fixture-camel-jolokia/target/` | Fixture JAR, `lib/` and `agents/` |
| `*/target/pmd.xml`, `*/target/spotbugsXml.xml` | Static analysis reports |

## Formatting

Spotless uses Palantir Java Format. It forbids wildcard imports and enforces
the import order. It runs `apply` in the `compile` phase.
