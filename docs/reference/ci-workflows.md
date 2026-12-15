# CI workflows

All workflows are in `.github/workflows/`. Actions are pinned to commit SHAs.
Dependabot checks Maven, GitHub Actions and the worker base image every week.

## Workflows

| Workflow | Trigger | What it runs | Publishes |
| --- | --- | --- | --- |
| `pr-builds.yml` (PR Builds) | Pull request to `main`. Not for Markdown, `docs/**` or `.LICENSE` changes. | `mvn verify` | No |
| `main-build.yml` (Build Main) | Push to `main` (same path filter), or manual | `mvn verify` | No |
| `static-analysis.yml` | Pull request to `main`. Not for README, `AGENTS.md`, `docs/**`, `plans/**` or `.LICENSE` changes. | `mvn verify -Pstatic-analysis -DskipTests` | No |
| `static-analysis-comment.yml` | After `Static Analysis` completes on a pull request | Posts the findings as a pull request comment | No |
| `quarkus-mcp-server.yml` | Pull request, push to `main` or manual, for fixture paths | Build, test and smoke-test the image on AMD64 and ARM64 | On `main` |
| `camel-jolokia.yml` | Pull request, push to `main` or manual, for fixture paths | Same as above for the Camel Jolokia fixture | On `main` |
| `saci-container.yml` | Pull request, push to `main` or manual, for `saci/`, `portal-tests/`, `fixtures/` and build files | Build the worker on AMD64 and ARM64. Smoke-test it. | On `main` |
| `full-integration-test.yml` | Manual only | Build Core. Run `mvn verify -Pcore-integration`. | No |

Markdown-only changes skip the build workflows. Documentation changes need no
build.

## Publishing

On `main`, each image workflow builds on native `ubuntu-latest` (AMD64) and
`ubuntu-24.04-arm` runners. Both builds must pass before the `publish` job
creates the `latest` and `sha-<commit>` manifests with `build-manifests.sh`.
The script checks that the result lists `linux/amd64` and `linux/arm64`.

| Image | Name |
| --- | --- |
| Quarkus MCP fixture | `quay.io/rhaf-ai/rhaf-portal-tests-fixture-quarkus-mcp-server` |
| Camel Jolokia fixture | `quay.io/rhaf-ai/rhaf-portal-tests-fixture-camel-jolokia` |
| Saci worker | `${CONTAINER_REGISTRY}/${CONTAINER_GROUP}/rhaf-portal-saci-worker` |

## Settings

| Name | Kind | Where | Used by | Default |
| --- | --- | --- | --- | --- |
| `QUAY_USERNAME` | Secret | `publish` environment | All image workflows | None. Publishing is skipped without it. |
| `QUAY_PASSWORD` | Secret | `publish` environment | All image workflows | None. Publishing is skipped without it. |
| `CONTAINER_REGISTRY` | Variable | Repository or organization | All image workflows | `quay.io` for the fixtures. None for the worker. |
| `CONTAINER_GROUP` | Variable | Repository or organization | All image workflows | The repository owner for the fixtures. None for the worker. |

## Artifacts

| Artifact | Workflow | Kept |
| --- | --- | --- |
| `test-reports` | PR Builds, Build Main | 14 days |
| `full-integration-test-reports` | Full Integration Test | 14 days |
| `pmd-reports`, `spotbugs-reports` | Static Analysis | 14 days |
| `static-analysis-report` | Static Analysis, on failure | 1 day |

## Guides

- [Run a Core revision in CI](../guides/run-a-core-revision-in-ci.md)
- [Publish container images from a fork](../guides/publish-images-from-a-fork.md)
- [Fix formatting and static analysis findings](../guides/fix-formatting-and-static-analysis.md)
