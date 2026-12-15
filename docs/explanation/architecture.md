# Architecture

This page shows how the parts of this repository work together. Use it to
decide where a new test or change belongs.

## The parts

```mermaid
flowchart LR
    subgraph Repo["rhaf-portal-tests"]
        T["portal-tests<br/>JUnit tests"]
        Q["Quarkus MCP fixture<br/>:8181"]
        C["Camel Jolokia fixture<br/>:8779"]
        P["plans/<br/>Saci plans"]
        W["saci/<br/>worker image"]
    end
    Core["Portal Core<br/>(separate repository)"]
    Op["Operator + cluster<br/>(separate repository)"]
    S["Saci backend"]

    T -- "starts and checks" --> Core
    T -- "starts and resets" --> Q
    T -- "starts" --> C
    Core -- "forwards MCP calls" --> Q
    Core -- "forwards MCP calls" --> C
    S -- "runs" --> W
    W -- "executes" --> P
    W -- "bundles" --> T
    P -- "checks" --> Op
```

| Part | Purpose | Guide |
| --- | --- | --- |
| `portal-tests/` | Java tests. Unit tests run alone. Integration tests start a real Core process. | [Run the tests](../guides/run-the-tests.md) |
| `fixtures/fixture-quarkus-mcp-server/` | An MCP target with synthetic state, fault controls and call records. | [Start the Quarkus fixture](../guides/start-the-quarkus-fixture.md) |
| `fixtures/fixture-camel-jolokia/` | An MCP target that shows Camel route MBeans. It also deploys to a cluster. | [Start the Camel fixture](../guides/start-the-camel-jolokia-fixture.md) |
| `plans/` | End-to-end plans for Saci. They test a real cluster. | [Saci specification](https://raw.githubusercontent.com/orpiske/midnight-saci/refs/heads/main/docs/write-plans/write-a-test-plan.md) |
| `saci/` | The worker image for Saci. | [Build the worker](../guides/build-and-run-the-saci-worker.md) |

## Two test levels

| Level | What runs | Needs | Run with |
| --- | --- | --- | --- |
| Native Java | `*Test.java` through Surefire | JDK 21, Maven | `mvn verify` |
| Core integration | `*IT.java` through Failsafe | A Core binary and its OpenAPI file. Linux and `cc`. | `mvn verify -Pcore-integration` |
| End to end | Saci plans | A Saci backend, a model provider and a cluster | See `plans/` |

The native Java tests never need Saci or a model provider. This rule keeps the
fast feedback loop independent of other systems.

## One integration scenario

Each `*IT.java` test follows the same life cycle. The harness class
[`CoreHarness`](../../portal-tests/src/test/java/ai/rhaf/portal/tests/CoreHarness.java)
runs it.

1. Reserve free loopback ports.
2. Start one or more fixtures. Wait until each answers on its health URL.
3. Start Core with fresh data. Wait until it answers.
4. Register the fixture URL with Core.
5. Call tools through Core. Read the fixture's `/control/state` as independent proof.
6. Stop every process in `close()`. A bad exit status fails the test.

Every scenario writes its logs and JSON evidence to
`portal-tests/target/core-integration/<scenario>-<random>/`.

For the reasons behind this design, read
[Why fixtures keep their own records](why-fixtures-and-observations.md).
