# Camel Jolokia fixture reference

The fixture is a Camel Main route that logs a greeting on a timer. A Jolokia
agent exposes the route MBeans over HTTP. The upstream Jolokia MCP JVM agent
exposes the same MBeans over MCP.

To run it, see [Start the Camel Jolokia fixture](../guides/start-the-camel-jolokia-fixture.md).

## Endpoints

| URL | Purpose | Where |
| --- | --- | --- |
| `http://localhost:8778/jolokia/` | Jolokia HTTP API | JVM or container, when you publish port 8778 |
| `http://localhost:8779/mcp` | MCP endpoint | JVM, container, Kubernetes Service |
| `http://localhost:9991/observe/health` | Camel health check. The chart probes it. | Container and pod |

The Helm chart's Service exposes port 8779 only. The Ingress routes `/mcp`.

## Route settings

| Camel property | Container environment variable | Helm value | Default |
| --- | --- | --- | --- |
| `camel.main.name` | `CAMEL_MAIN_NAME` | `camel.name` | `CamelJolokia` |
| `greeting` | `GREETING` | `camel.greeting` | `Hello World` |
| `timer.period` | `TIMER_PERIOD` | `camel.timerPeriod` | `2000` ms in the JAR. `10s` in the chart. |

The route has the ID `hello`. Its MBean name looks like
`org.apache.camel:context=CamelJolokia,type=routes,name="hello"`.

## MCP tools

The Jolokia MCP agent provides these tools:

| Tool | Purpose |
| --- | --- |
| `listMBeans` | List MBean names. |
| `listMBeanAttributes` | List the attributes of one MBean. |
| `readMBeanAttribute` | Read one attribute. |
| `writeMBeanAttribute` | Write one attribute. |
| `listMBeanOperations` | List the operations of one MBean. |
| `executeMBeanOperation` | Run one operation. |

Write and execute tools change JVM state. Do not expose the fixture to an
untrusted network.

## Check scripts

Run them from the fixture directory or by their repository path. They need
Bash, `curl` and `jq`.

| Script | Default URL | Success output |
| --- | --- | --- |
| `scripts/test-jolokia.sh [URL]` | `http://127.0.0.1:8778/jolokia` | The name of a started route MBean |
| `scripts/test-mcp.sh [URL]` | `http://127.0.0.1:8779/mcp` | `<route MBean> is Started` |

`test-mcp.sh` opens an MCP session, lists the MBeans, reads the `State`
attribute of the route and closes the session.

## Helm values

The chart is `fixtures/fixture-camel-jolokia/chart`.

| Value | Default | Meaning |
| --- | --- | --- |
| `image` | `quay.io/rhaf-ai/rhaf-portal-tests-fixture-camel-jolokia:latest` | Full image name and tag |
| `imagePullPolicy` | `Always` | Kubernetes pull policy |
| `camel.name` | `CamelJolokia` | `CAMEL_MAIN_NAME` |
| `camel.greeting` | `Hello World` | `GREETING` |
| `camel.timerPeriod` | `10s` | `TIMER_PERIOD` |
| `ingress.enabled` | `true` | Create an Ingress |
| `ingress.host` | `camel-jolokia.test` | Host name. Required when the Ingress is on. |
| `ingress.tlsSecretName` | empty | TLS Secret. Empty uses the controller's default certificate. |
| `ingress.className` | empty | Ingress class |
| `ingress.annotations` | `{}` | Ingress annotations |

The pod runs as non-root with all capabilities dropped and has no service
account token.

## Image

| Item | Value |
| --- | --- |
| Base | `registry.access.redhat.com/ubi9/openjdk-21-runtime` |
| User | 185 |
| Declared ports | 8779, 9991 |
| Published image | `quay.io/rhaf-ai/rhaf-portal-tests-fixture-camel-jolokia` |
