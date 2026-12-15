# Run a Core revision in CI

**You will:** run the Core integration tests in GitHub Actions against any Core branch, tag or commit.
**Time:** about 30 minutes of waiting. **Needs:** permission to run workflows in this repository.

The manual workflow `full-integration-test` builds Core from source and runs
`mvn verify -Pcore-integration`. It does not run on pull requests.

## Steps

1. Open **Actions → Full Integration Test → Run workflow**.
2. Set the inputs.

   | Input | Meaning | Default |
   | --- | --- | --- |
   | `core_ref` | Core branch, tag or commit. It must have the lifecycle and catalog APIs. **Required.** | None |
   | `core_repo` | Core repository as `owner/repo` | `rhaf-ai/rhaf-portal-core` |

3. To test a pull request from a public fork, set `core_repo` to the fork's
   `owner/repo`. Set `core_ref` to the pull request's source branch.
4. Choose **Run workflow**.

   With the GitHub CLI:

   ```sh
   gh workflow run full-integration-test.yml -f core_ref=<ref> -f core_repo=<owner/repo>
   ```

## Check that it worked

- The run summary shows a **Portal Core source** table with the repository,
  requested ref, branch and commit.
- The test summary lists the passed tests.
- The artifact `full-integration-test-reports` holds Surefire and Failsafe
  reports and `portal-tests/target/core-integration/`. It is kept for 14 days.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| Checkout step fails | Wrong `core_ref` or private fork | Use an existing ref in a public repository. |
| `cargo openapi --check` fails | The committed `openapi.json` is out of date | Regenerate it in Core and push the change. |
| A test fails | Core behavior differs from the test | Download the artifact and read the logs in `core-integration/`. |
| The job runs more than 45 minutes | Timeout | Run again. Report slow builds. |

## Next

- [Run the Core integration tests locally](run-core-integration-tests.md)
