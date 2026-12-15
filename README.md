# RHAF Portal Tests

Tests and test infrastructure for RHAF Portal. This repository has Java tests
for Portal Core, controlled MCP fixtures, a Saci worker image, end-to-end Saci
plans and the CI workflows that run them.

New here? Do the [10-minute tutorial](docs/getting-started.md).

## Find your goal

### Verify

| I want to… | Read |
| --- | --- |
| Build the repository and run the tests | [Run the tests](docs/guides/run-the-tests.md) |
| Test a real Portal Core binary | [Run the Core integration tests](docs/guides/run-core-integration-tests.md) |
| Test any Core branch or fork in CI | [Run a Core revision in CI](docs/guides/run-a-core-revision-in-ci.md) |
| Fix a formatting or static analysis failure | [Fix formatting and static analysis findings](docs/guides/fix-formatting-and-static-analysis.md) |

### Use a fixture

| I want to… | Read |
| --- | --- |
| Run the Quarkus MCP fixture | [Start the Quarkus MCP fixture](docs/guides/start-the-quarkus-fixture.md) |
| Run the Camel Jolokia fixture | [Start the Camel Jolokia fixture](docs/guides/start-the-camel-jolokia-fixture.md) |
| Register a fixture with Portal Core | [Try a fixture with Portal](docs/guides/try-a-fixture-with-portal.md) |
| Deploy the Camel fixture to Minikube | [Deploy to Minikube](docs/guides/deploy-camel-fixture-to-minikube.md) |
| Deploy the Camel fixture to OpenShift | [Deploy to OpenShift](docs/guides/deploy-camel-fixture-to-openshift.md) |
| Use my own host name or certificate | [Expose the fixture on Kubernetes](docs/guides/expose-the-camel-fixture-on-kubernetes.md) |

### Extend

| I want to… | Read |
| --- | --- |
| Add a Core integration test | [Add a Core integration test](docs/guides/add-a-core-integration-test.md) |
| Add a tool to the Quarkus fixture | [Add a fixture tool](docs/guides/add-a-fixture-tool.md) |

### Operate

| I want to… | Read |
| --- | --- |
| Build the Saci worker image | [Build and run the Saci worker image](docs/guides/build-and-run-the-saci-worker.md) |
| Use `oc ols` in the worker | [Use the OpenShift Lightspeed CLI](docs/guides/use-the-openshift-lightspeed-cli.md) |
| Publish images from my fork | [Publish container images from a fork](docs/guides/publish-images-from-a-fork.md) |
| Run an end-to-end plan | See [`plans/`](plans/). The [operator lifecycle plan](plans/rhaf-operator-lifecycle.md) checks singleton installation, Core rollout, invalid configuration and registration ownership on a dedicated OpenShift cluster. |

### Understand and look up

| I want to… | Read |
| --- | --- |
| See how the parts fit together | [Architecture](docs/explanation/architecture.md) |
| Look up a term | [Glossary](docs/explanation/glossary.md) |
| Know why fixtures record calls | [Why fixtures keep their own records](docs/explanation/why-fixtures-and-observations.md) |
| Look up Quarkus fixture endpoints and settings | [Quarkus MCP fixture reference](docs/reference/fixture-quarkus-mcp-api.md) |
| Look up Camel fixture settings and Helm values | [Camel Jolokia fixture reference](docs/reference/fixture-camel-jolokia.md) |
| Look up Maven profiles and properties | [Maven profiles and properties](docs/reference/maven-profiles-and-properties.md) |
| Look up `make` targets | [Make targets](docs/reference/make-targets.md) |
| Look up ports | [Ports and URLs](docs/reference/ports-and-urls.md) |
| Look up CI workflows and secrets | [CI workflows](docs/reference/ci-workflows.md) |
| Fix an error | [Troubleshooting](docs/troubleshooting.md) |

## Quick start

You need JDK 21 and Maven 3.9 or later.

```sh
mvn verify
```

Expected result: `BUILD SUCCESS`. The native Java tests need no Saci backend,
model provider, Core or cluster.

## Repository layout

| Path | Contents |
| --- | --- |
| `portal-tests/` | JUnit tests and Core integration tests |
| `fixtures/fixture-quarkus-mcp-server/` | [Controlled HTTP MCP server](fixtures/fixture-quarkus-mcp-server/README.md) |
| `fixtures/fixture-camel-jolokia/` | [Camel route with Jolokia and MCP](fixtures/fixture-camel-jolokia/README.md) |
| `saci/` | [Saci worker image](saci/README.md) |
| `plans/` | End-to-end test plans written for Saci |
| `docs/` | Guides, reference and explanation |
| `.github/` | CI workflows and report scripts |

## Contribute

Before you open a pull request, run these commands from the repository root:

```sh
mvn spotless:check -pl '!fixtures/fixture-camel-jolokia'
mvn verify
mvn verify -Pstatic-analysis
```

Write technical text in ASD-STE100 Simplified Technical English. Agents: read
[`AGENTS.md`](AGENTS.md).

## License

[Apache License 2.0](.LICENSE).
