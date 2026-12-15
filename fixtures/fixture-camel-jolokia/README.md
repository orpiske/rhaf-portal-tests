# Camel Jolokia fixture

A Camel Main route that logs a greeting on a timer. A Jolokia agent exposes the
route MBeans over HTTP, and the Jolokia MCP agent exposes them over MCP at
`http://localhost:8779/mcp`.

Use it as a real MCP target for Portal Core, the operator and client tests.

## Quick start

```sh
cd fixtures/fixture-camel-jolokia
mvn clean package
```

Then follow [Start the Camel Jolokia fixture](../../docs/guides/start-the-camel-jolokia-fixture.md).

## Documentation

| Goal | Page |
| --- | --- |
| Run it on your machine | [Start the Camel Jolokia fixture](../../docs/guides/start-the-camel-jolokia-fixture.md) |
| Deploy to Minikube | [Deploy to Minikube](../../docs/guides/deploy-camel-fixture-to-minikube.md) |
| Deploy to OpenShift | [Deploy to OpenShift](../../docs/guides/deploy-camel-fixture-to-openshift.md) |
| Use a custom host or certificate | [Expose on Kubernetes](../../docs/guides/expose-the-camel-fixture-on-kubernetes.md) |
| Register it with Portal | [Try a fixture with Portal](../../docs/guides/try-a-fixture-with-portal.md) |
| Look up settings, tools and Helm values | [Camel Jolokia reference](../../docs/reference/fixture-camel-jolokia.md) |
| Look up `make` targets | [Make targets](../../docs/reference/make-targets.md) |

## Layout

| Path | Contents |
| --- | --- |
| `src/main/java/.../FixtureMain.java` | Starts Camel Main. |
| `src/main/java/.../MyRouter.java` | The `hello` timer route. |
| `src/main/resources/application.properties` | Defaults and environment variable mapping. |
| `Containerfile` | Image build. |
| `chart/` | Helm chart. |
| `scripts/` | Check scripts and the Minikube and OpenShift helpers. |
| `Makefile` | Entry points for the helper scripts. |
