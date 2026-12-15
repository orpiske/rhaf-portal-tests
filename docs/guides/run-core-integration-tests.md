# Run the Core integration tests

**You will:** run the `*IT.java` tests against a real Portal Core binary.
**Time:** 15 to 30 minutes, mostly to build Core. **Needs:** see the checklist.

Each test starts Core on loopback with fresh data and controlled MCP targets.
The tests also compare Core's OpenAPI document with the schema that Core serves.

## Before you start

| Need | Check with | Why |
| --- | --- | --- |
| Linux | `uname -s` prints `Linux` | The deletion test injects a failure with a shared library. |
| C compiler named `cc` | `cc --version` | The same test compiles `fail-final-registry-save.c`. |
| JDK 21 and Maven 3.9 or later | `java -version`, `mvn -version` | Builds and runs the tests. |
| Rust toolchain | `cargo --version` | Builds Core. |
| A Core revision with the forward lifecycle and product catalog APIs and progressive namespace support | See step 1 | The tests call these APIs. |

The Core revision must include these changes:

- [Core issue #13](https://github.com/rhaf-ai/rhaf-portal-core/issues/13),
  [#15](https://github.com/rhaf-ai/rhaf-portal-core/issues/15) and
  [#16](https://github.com/rhaf-ai/rhaf-portal-core/issues/16)
- [Core PR #119](https://github.com/rhaf-ai/rhaf-portal-core/pull/119)

The Core executable must be dynamically linked.

## Steps

1. Clone Core and select the revision to test.

   ```sh
   git clone https://github.com/rhaf-ai/rhaf-portal-core.git
   cd rhaf-portal-core
   git checkout <branch-tag-or-commit>
   ```

2. Build Core and check that its OpenAPI file is current.

   ```sh
   cargo build --locked -p rhaf-portal-core
   cargo openapi --check crates/rhaf-api/openapi.json
   ```

   Expected result: both commands exit with status 0. The binary is
   `target/debug/rhaf-portal-core`.

3. Go to the root of this repository. Run the integration profile with absolute
   paths.

   ```sh
   mvn verify -Pcore-integration \
     -Dcore.binary=/absolute/path/to/rhaf-portal-core/target/debug/rhaf-portal-core \
     -Dcore.openapi=/absolute/path/to/rhaf-portal-core/crates/rhaf-api/openapi.json
   ```

   Maven builds both fixtures, generates a Java client from the OpenAPI file,
   and runs the `*IT.java` classes.

4. Run one test class. Use `-Dit.test` and keep the profile and properties.

   ```sh
   mvn verify -Pcore-integration -Dit.test=CoreFailedWriteIT \
     -Dcore.binary=... -Dcore.openapi=...
   ```

## Check that it worked

- Maven prints `BUILD SUCCESS`.
- Failsafe reports are in `portal-tests/target/failsafe-reports/`.
- Evidence is in `portal-tests/target/core-integration/`. Each scenario has its
  own directory with Core logs, fixture logs and saved JSON.

## What the tests cover

| Test class | Behavior checked |
| --- | --- |
| `CoreGeneratedClientIT` | The generated client works against the served schema. |
| `CoreCatalogIT` | Core loads a product catalog and rejects an invalid catalog as a whole. |
| `CoreForwardLifecycleIT` | Registration, replacement and restart. |
| `CoreForwardStartupIT` | Core finds current tools at startup and keeps disabled capabilities. |
| `CoreForwardReservationIT` | Namespace reservations survive restart. |
| `CoreForwardDeletionIT` | Deletion, and a registry write failure that the test injects. Needs `cc`. |
| `CoreForwardReconnectIT` | Back-off, log level, and pauses after authentication denial. |
| `CoreStaleDiscoveryIT` | Core rejects discovery from a replaced address. |
| `CoreNamespaceRoutingIT` | The same tool name routes to different targets. |
| `CoreProgressiveNamespacesIT` | List, search, describe and invoke through progressive namespaces. |
| `CoreFailedWriteIT` | Core does not replay a failed write. |

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `Set -Dcore.binary to the Core executable` | The property is missing | Add `-Dcore.binary=<absolute path>`. |
| `Core executable is missing or cannot run` | Wrong path or no execute bit | Check the path with `ls -l`. |
| `Fixture JAR is missing` | Maven did not build the fixtures | Run Maven from the repository root. |
| OpenAPI generation fails | `core.openapi` is missing or wrong | Pass the absolute path to `openapi.json`. |
| `Process did not become ready` | Core or a fixture crashed at startup | Open the log that the message names. |
| Deletion test fails to compile C | No `cc`, or not Linux | Use Linux and install a C compiler. |

See [Troubleshooting](../troubleshooting.md) for more.

## Next

- [Add a Core integration test](add-a-core-integration-test.md)
- [Run a Core revision in CI](run-a-core-revision-in-ci.md)
- [Maven profiles and properties](../reference/maven-profiles-and-properties.md)
