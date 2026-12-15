# Glossary

Short definitions of the terms in this repository.

| Term | Meaning |
| --- | --- |
| RHAF | The product family that Portal belongs to. |
| Portal Core, Core | The Rust service that these tests check. Source: [rhaf-portal-core](https://github.com/rhaf-ai/rhaf-portal-core). |
| Operator | The Kubernetes operator that installs Core on a cluster. The [operator lifecycle plan](../../plans/rhaf-operator-lifecycle.md) tests it. |
| Portal CLI | The `rhaf-portal-cli` program from the operator checkout. It registers MCP targets with Core. |
| MCP | Model Context Protocol. Clients use it to find and call tools. |
| MCP target | An MCP server that Core forwards to. |
| Forward, registration | A record in Core that sends calls for a namespace to one MCP target. |
| Namespace | A name prefix that Core puts on the tools of a registered target. |
| Fixture | A small program that these tests start as a controlled MCP target. |
| Quarkus MCP fixture | The fixture with two tools and a control API. See [fixture reference](../reference/fixture-quarkus-mcp-api.md). |
| Camel Jolokia fixture | The fixture that exposes Camel route MBeans through MCP. See [fixture reference](../reference/fixture-camel-jolokia.md). |
| Jolokia | A JVM agent. It exposes JMX MBeans over HTTP. |
| Observation | A record that the Quarkus fixture keeps for each tool call. Tests read it from `/control/state`. |
| Saci | The tool that runs end-to-end test plans. The plans are in `plans/`. |
| Saci worker | The container image that runs a Saci plan. It also holds these tests. See [build the worker](../guides/build-and-run-the-saci-worker.md). |
| Wanaku | The MCP router that Core builds on. The `wanaku` CLI lists registered tools. |
| Evidence | The logs and JSON files that a Core integration test keeps in `portal-tests/target/core-integration/`. |
| Harness | The Java class `CoreHarness`. It starts Core and the fixtures for one test. |
| Surefire | The Maven plugin that runs `*Test.java` unit tests. |
| Failsafe | The Maven plugin that runs `*IT.java` integration tests in the `core-integration` profile. |
| Spotless | The Maven plugin that formats Java code. |
