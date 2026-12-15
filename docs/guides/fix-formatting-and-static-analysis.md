# Fix formatting and static analysis findings

**You will:** make the Java code pass Spotless, PMD and SpotBugs.
**Time:** about 5 minutes. **Needs:** JDK 21 and Maven.

## Formatting

Spotless uses Palantir Java Format. It forbids wildcard imports and enforces
the import order. It runs during `compile` and **rewrites your files**.

1. Format the code.

   ```sh
   mvn spotless:apply -pl '!fixtures/fixture-camel-jolokia'
   ```

2. Check the format without changes.

   ```sh
   mvn spotless:check -pl '!fixtures/fixture-camel-jolokia'
   ```

Expected result: `BUILD SUCCESS`. Commit the files that changed.

The `-pl '!fixtures/fixture-camel-jolokia'` option skips the Camel Jolokia
fixture. That module does not configure Spotless, and a root-level Spotless goal
fails on it.

## Static analysis

PMD and SpotBugs run in the `static-analysis` profile.

1. Run the analysis.

   ```sh
   mvn verify -Pstatic-analysis
   ```

2. Read the reports in each module's `target/` directory.

   | Tool | Report |
   | --- | --- |
   | PMD | `target/pmd.xml` |
   | SpotBugs | `target/spotbugsXml.xml` |

3. Fix the finding in the code. Use an exclusion only with a reason. The
   SpotBugs exclusion filter is [`spotbugs-exclude.xml`](../../spotbugs-exclude.xml).
   For PMD, use a narrow `@SuppressWarnings("PMD.<Rule>")` with a comment, as
   `CoreHarness` does for hard-coded loopback addresses.

SpotBugs reports findings at the `High` threshold. PMD also checks test code.

## Check that it worked

`mvn verify -Pstatic-analysis` ends with `BUILD SUCCESS` and no violations.

## In pull requests

The `Static Analysis` workflow runs these checks. When they fail, a second
workflow adds the findings to the pull request as a comment. See
[CI workflows](../reference/ci-workflows.md).

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| Wildcard import error | `import x.*;` | Import each class by name. |
| Spotless changes files in CI only | You did not commit the formatted files | Run `mvn spotless:apply -pl '!fixtures/fixture-camel-jolokia'` and commit. |
| SpotBugs reports a new finding | Code change | Fix it, or add a narrow filter with a reason. |
