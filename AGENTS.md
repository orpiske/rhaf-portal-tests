# RHAF Portal Tests

Java tests and Saci worker infrastructure for RHAF Portal. The optional
Core integration profile tests a real Core process with controlled MCP targets.

Humans and agents use the same documentation. Start at [`README.md`](README.md).
It has a goal index. Each guide lists prerequisites, steps, the expected result
and fixes.

## Commands

Run all commands from the repository root.

| Goal | Command |
| --- | --- |
| Build without tests | `mvn -DskipTests package` |
| Build and run the native tests | `mvn verify` |
| Run the Core integration tests | `mvn verify -Pcore-integration -Dcore.binary=/abs/path/rhaf-portal-core -Dcore.openapi=/abs/path/openapi.json` |
| Run one integration test | add `-Dit.test=CoreFailedWriteIT` |
| Run static analysis | `mvn verify -Pstatic-analysis` |
| Check formatting | `mvn spotless:check -pl '!fixtures/fixture-camel-jolokia'` |
| Format the code | `mvn spotless:apply -pl '!fixtures/fixture-camel-jolokia'` |

## Which guide for which task

| Task | Guide |
| --- | --- |
| Change Java code | [Run the tests](docs/guides/run-the-tests.md), then [Fix formatting and static analysis findings](docs/guides/fix-formatting-and-static-analysis.md) |
| Add a Core integration test | [Add a Core integration test](docs/guides/add-a-core-integration-test.md) |
| Change the Quarkus fixture | [Add a fixture tool](docs/guides/add-a-fixture-tool.md), [reference](docs/reference/fixture-quarkus-mcp-api.md) |
| Change the Camel fixture, chart or scripts | [Camel Jolokia reference](docs/reference/fixture-camel-jolokia.md), [Make targets](docs/reference/make-targets.md) |
| Change the worker image | [Build and run the Saci worker image](docs/guides/build-and-run-the-saci-worker.md) |
| Change a workflow | [CI workflows](docs/reference/ci-workflows.md) |
| Understand an error | [Troubleshooting](docs/troubleshooting.md) |
| Learn a term | [Glossary](docs/explanation/glossary.md) |

## Project structure

```text
rhaf-portal-tests/
  pom.xml                       # Parent POM: Java 21, Spotless, static-analysis profile
  spotbugs-exclude.xml          # SpotBugs exclusion filter
  build-manifests.sh            # Builds and checks multi-platform image manifests
  portal-tests/
    pom.xml                     # core-integration profile
    src/test/java/ai/rhaf/portal/tests/
      *Test.java                # Surefire unit tests
      *IT.java                  # Failsafe Core integration tests
      CoreHarness.java          # Starts Core and fixtures for one scenario
      CoreRouteContract.java    # Compares served OpenAPI with core.openapi, validates responses
    src/core-integration/java/  # Tests that use the generated OpenAPI client
    src/test/c/                 # C source that injects a registry write failure
  fixtures/
    fixture-quarkus-mcp-server/ # Controlled Quarkus HTTP MCP target and its tests
    fixture-camel-jolokia/      # Camel route with a Jolokia MCP agent, chart, scripts
  plans/                        # End-to-end Saci test plans (see rules below)
    common/  setup/             # Shared procedures and setup notes
  saci/                         # Saci worker image
  docs/                         # Guides, reference, explanation, troubleshooting
  .github/workflows/            # CI. See docs/reference/ci-workflows.md
  .oss-ai-helper-rules/         # Settings for the OSS helper tool
```

## Code style and conventions

- Java 21. Spotless formats with Palantir Java Format and **rewrites files
  during `compile`**. Commit those changes.
- Wildcard imports are forbidden. Spotless enforces the import order.
- Surefire runs `*Test.java`. Failsafe runs `*IT.java` in the `core-integration`
  profile.
- Keep the native Java test suite runnable without Saci or a model provider.

## Rules for code generation

Prioritize clarity, stability and ease of maintenance:

- Keep test infrastructure simple and predictable. Prefer explicit setup to
  hidden behavior in base classes.
- Each test must be readable on its own, without a trace through layers of
  inheritance.
- Use descriptive method and variable names. Long, self-documenting names are
  better than short ones.
- Do not add retry or polling logic unless the test checks an inherently
  asynchronous operation. A test that needs retries to pass hides flaky behavior.
- Process lifecycle is deterministic: start, health-check, use, shut down.
  Always clean up in `@AfterAll` or `@AfterEach`, or in try-with-resources
  (`CoreHarness`).
- Do not add a dependency without a reason.
- Do not catch and swallow exceptions in test setup or teardown.
- Missing required infrastructure must stay visible as missing evidence. A
  skipped test does not show success.

## Gotchas

- Run Maven from the repository root. Portal tests start the packaged fixture
  JARs from `fixtures/*/target/`.
- `target/` directories hold generated output. Do not edit them.
- The `core-integration` profile needs Linux, `cc`, `-Dcore.binary` and
  `-Dcore.openapi`. See [Run the Core integration tests](docs/guides/run-core-integration-tests.md).
- Use only synthetic data and tokens in fixtures and tests.
- Use `git mv` to move versioned files, to keep history.

## Rules for `plans/`

End-to-end test plans use Saci Markdown format. Follow the
[Saci specification](https://raw.githubusercontent.com/orpiske/midnight-saci/refs/heads/main/docs/write-plans/write-a-test-plan.md).
Do not apply the documentation templates in `docs/` to plans.

## Rules for documentation

- Write in ASD-STE100 Simplified Technical English: short sentences, one idea
  each, active voice, one term for one meaning.
- Organize by goal. Put a task in a guide in `docs/guides/`. Put lookup facts in
  `docs/reference/`. Put background in `docs/explanation/`.
- Every guide uses the same sections: goal line, **Before you start**, **Steps**
  (numbered, each with a command and the expected result), **Check that it
  worked**, **If it fails**, **Next**.
- Give each command its working directory (usually the repository root).
- Write each fact once. Link to it from other pages.
- When you change a command, setting, port or workflow, update the guide and the
  reference page in the same change. Add the page to the goal index in
  [`README.md`](README.md).
- Keep `README.md` short. Keep module READMEs to a quick start and links.

## Verifying changes on CI

Pull request and `main` builds run `mvn verify`. Static analysis runs
separately. The manual `full-integration-test` workflow builds the Core
revision that you choose and runs the Core integration profile. See
[CI workflows](docs/reference/ci-workflows.md).
