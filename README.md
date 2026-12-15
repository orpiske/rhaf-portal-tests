# RHAF Portal Tests

Tests and test infrastructure for RHAF Portal. The repository contains a Java
test scaffold, a controlled HTTP MCP fixture, code quality checks, CI workflows,
a Saci worker image, and black-box tests for Portal Core.

## Build

Install JDK 21 and Maven 3.9 or later, then run:

```bash
mvn verify
```

Portal test sources are in `portal-tests/src/test/java/ai/rhaf/portal/tests`.
Name test classes `*Test.java`. Results are written to each module's
`target/surefire-reports/`. Java tests run
without a Saci backend or model provider.

## Core integration tests

Build Portal Core from a revision that implements the forward lifecycle and
product catalog APIs (Core issues #13, #15, and #16). In the Core checkout, run
`cargo openapi --check crates/rhaf-api/openapi.json` to check the schema against
the generator. Run the integration profile from the root of this repository:

```bash
mvn verify -Pcore-integration \
  -Dcore.binary=/absolute/path/to/rhaf-portal-core \
  -Dcore.openapi=/absolute/path/to/core/crates/rhaf-api/openapi.json
```

Run the profile on Linux with a C compiler available as `cc`. The deletion
test compiles a shared library to inject a registry write failure into Core.
Use a Core build that includes the progressive namespace support from
[Core PR #119](https://github.com/rhaf-ai/rhaf-portal-core/pull/119).
The profile requires a dynamically linked Core executable and its matching OpenAPI
document. Maven generates and compiles a Java client
from that document. The integration tests compare the document with the schema
served by Core and use the generated client against the same Core revision.
Each scenario starts Core on loopback with fresh data. Maven
writes test results to `portal-tests/target/failsafe-reports/` and retains
process logs and fixture observations in `portal-tests/target/core-integration/`.

## Controlled HTTP MCP fixture

The [test MCP server](fixtures/fixture-quarkus-mcp-server/README.md) provides typed tools,
synthetic state, optional authentication, catalog changes, fault controls, and
request observations. Use its `/mcp` URL as a real HTTP target for gateway,
operator, and client tests. Build and test it with the root `mvn verify` command.
The fixture guide includes local startup, container startup, reset, and test
lifecycle examples.

## Camel route with Jolokia and MCP

The `fixture-camel-jolokia` module runs a Camel Main route that logs a greeting
on a timer. An embedded Jolokia servlet exposes the route MBeans at
`http://localhost:8778/jolokia/`. The upstream Jolokia MCP JVM agent
serves the same MBeans through MCP at `http://localhost:8779/mcp`.

| Camel property | Container environment variable | Helm value | Default |
| --- | --- | --- | --- |
| `camel.main.name` | `CAMEL_MAIN_NAME` | `camel.name` | `CamelJolokia` |
| `greeting` | `GREETING` | `camel.greeting` | `Hello World` |
| `timer.period` | `TIMER_PERIOD` | `camel.timerPeriod` | `2000` ms |

To start the fixture directly, run these commands from `fixtures/fixture-camel-jolokia`
with JDK 21 and Maven.

```sh
mvn clean package
java --add-opens=java.base/java.lang=ALL-UNNAMED \
  -Djava.util.logging.manager=org.jboss.logmanager.LogManager \
  -Dquarkus.http.host=127.0.0.1 -Dquarkus.log.file.enable=false \
  -javaagent:target/agents/jolokia-mcp-agent-jvm.jar \
  -cp 'target/camel-jolokia.jar:target/lib/*' ai.rhaf.portal.fixtures.jolokia.FixtureMain
```

Check a direct JVM launch from a second terminal in the fixture directory.

```sh
scripts/test-jolokia.sh
scripts/test-mcp.sh
```

To run it in a container, build the image from the repository root.

```sh
podman build -t localhost/camel-jolokia -f fixtures/fixture-camel-jolokia/Containerfile fixtures/fixture-camel-jolokia
podman run --rm --name camel-jolokia -p 127.0.0.1:8778:8778 -p 127.0.0.1:8779:8779 \
  -e GREETING="Hello from Camel" -e TIMER_PERIOD=1000 localhost/camel-jolokia
```

Once the container logs the greeting, run the checks from the repository root
in another terminal. They require Bash, curl, and jq.

```sh
fixtures/fixture-camel-jolokia/scripts/test-jolokia.sh
fixtures/fixture-camel-jolokia/scripts/test-mcp.sh
```

### Build and deploy the image to Minikube or OpenShift

Run the Make targets from the repository root. The fixture's Bash scripts
handle image transfer and Helm deployment.

#### Minikube

Start Minikube and enable its Ingress addon, then build, load, and deploy
the image.

```sh
make -C fixtures/fixture-camel-jolokia dev-minikube
```

Set `MINIKUBE_PROFILE` to use a different profile or `INGRESS_HOST` to set
your own hostname. The deployment uses the ingress controller's default
TLS certificate.

#### OpenShift

Log in with `oc login` as a user with an access token and select a project
where you can push images. Then build, push, and deploy the image.

```sh
make -C fixtures/fixture-camel-jolokia dev-openshift-local
```

The script discovers the integrated registry's existing external host and
configures Helm to pull from its internal service. Set `OPENSHIFT_REGISTRY`
to override the discovered host. TLS verification is enabled for the push
except on the OpenShift Local registry under `*.apps-crc.testing`. Set
`OPENSHIFT_TLS_VERIFY=true` to verify its certificate when trusted locally.
The deployment uses the default OpenShift ingress router and certificate.

For image-only workflows, use `image-minikube` or `image-openshift`. For an
existing image, use `deploy-minikube` or `deploy-openshift`. Set a new tag
in `LOCAL_IMAGE` (Minikube) or `OPENSHIFT_IMAGE_TAG` (OpenShift) to roll out
a new build. Both deploy targets print the MCP endpoint.

### Access the endpoints on Kubernetes

Point a test hostname at your ingress controller. To use a custom certificate,
set `ingress.tlsSecretName` to a TLS Secret for that host in the release
namespace. Use a private ingress or configure access controls on the controller.
The management endpoint allows clients to inspect and change JVM state. If the
certificate uses a private CA, set `CURL_CA_BUNDLE` to the CA certificate file.

```sh
helm upgrade --install camel-jolokia fixtures/fixture-camel-jolokia/chart --wait \
  --set ingress.host=camel.example.test --set ingress.tlsSecretName=camel-tls
fixtures/fixture-camel-jolokia/scripts/test-jolokia.sh https://camel.example.test/jolokia
fixtures/fixture-camel-jolokia/scripts/test-mcp.sh https://camel.example.test/mcp
```

For a cluster-only installation, disable the Ingress and forward both
Service ports. Run the same checks with their default local URLs.

```sh
helm upgrade --install camel-jolokia fixtures/fixture-camel-jolokia/chart --wait --set ingress.enabled=false
kubectl port-forward svc/camel-jolokia 8778:8778 8779:8779
```

To install a specific Camel Jolokia build, set the Helm `image` value to the
full image name and tag.

## Fixture container images

GitHub Actions builds and tests each fixture image on native AMD64 and ARM64
runners. On `main`, the workflows publish and verify multi-platform `latest`
and `sha-<commit>` tags when both the `QUAY_USERNAME` and `QUAY_PASSWORD`
`publish` environment secrets are set.

- `quay.io/rhaf-ai/rhaf-portal-tests-fixture-quarkus-mcp-server`
- `quay.io/rhaf-ai/rhaf-portal-tests-fixture-camel-jolokia`

To publish from a fork, set the same secrets in the fork. The workflows use the
`CONTAINER_REGISTRY` and `CONTAINER_GROUP` repository variables, which default
to `quay.io` and the GitHub repository owner. For example, set
`CONTAINER_GROUP` to `orpiske` to publish
`quay.io/orpiske/rhaf-portal-tests-fixture-camel-jolokia` and the corresponding
Quarkus image. To deploy a fork's Camel image, set the Helm `image` value to its
full image name and tag.

## Try the Camel Jolokia fixture with Portal

Start Portal Core on port 8080. Have the Wanaku CLI available on your PATH.
Run the Portal CLI commands from the operator checkout, where the CLI is
available at `./build/rhaf-portal-cli`. Portal Core must be able to reach the
fixture at `localhost:8779`.

1. Start the fixture in a terminal and leave it running.

   ```sh
   podman run --rm --name fixture-camel-jolokia -p 127.0.0.1:8779:8779 \
     quay.io/rhaf-ai/rhaf-portal-tests-fixture-camel-jolokia:latest
   ```

2. In another terminal, register the fixture's MCP endpoint with Portal Core.

   ```sh
   ./build/rhaf-portal-cli create camel-jolokia --core-url http://localhost:8080 \
     --address http://localhost:8779/mcp --namespace-base jolokia
   ```

3. Check that the registration state is `active`.

   ```sh
   ./build/rhaf-portal-cli get camel-jolokia --core-url http://127.0.0.1:8080
   ```

   ```text
   Name: "camel-jolokia"
   State: active
   Address: "http://localhost:8779/mcp"
   Namespace base: "jolokia"
   ```

4. Use the Wanaku CLI to list the registered tools.

   ```sh
   wanaku tools list --no-auth --host http://localhost:8080
   ```

   Look for these tools in the `jolokia-all` namespace. Their type is
   `mcp-forward`, and their URI is `http://localhost:8779/mcp`.

   - `listMBeans`
   - `listMBeanAttributes`
   - `readMBeanAttribute`
   - `writeMBeanAttribute`
   - `listMBeanOperations`
   - `executeMBeanOperation`

## Code quality

The build uses Spotless with Palantir Java Format, forbids wildcard imports, and
enforces import order. Spotless applies formatting during `compile`.

```bash
mvn spotless:check
mvn verify -Pstatic-analysis
```

The `static-analysis` profile enables PMD and SpotBugs. Their reports are written
to `target/`. The SpotBugs exclusion filter is `spotbugs-exclude.xml`.

## CI and containers

Pull requests and pushes to `main` run the Java suite. Static analysis publishes
reports and a separate workflow adds the results to pull requests. The manual
`full-integration-test` workflow builds Portal Core and runs the Core
integration profile. Set `core_ref` to a branch, tag, or commit. The
`core_repo` input defaults to `rhaf-ai/rhaf-portal-core`. To test a pull
request from a public fork, set `core_repo` to the fork's `owner/repo`
and `core_ref` to the pull request's source branch.

The Saci container workflow builds on native AMD64 and ARM64 runners. Pull
requests build and smoke-test the worker. Main builds publish architecture
images and combined `sha-<commit>` and `latest` manifests. Publishing uses the
organization variables `CONTAINER_REGISTRY` and `CONTAINER_GROUP` and the
`publish` environment secrets `QUAY_USERNAME` and `QUAY_PASSWORD`.

See [Saci worker instructions](saci/README.md) for local builds and execution.
Use the [operator lifecycle plan](plans/rhaf-operator-lifecycle.md) to check
singleton installation, Core rollout, invalid configuration, and registration
ownership on a dedicated OpenShift cluster.
Dependabot checks Maven dependencies, GitHub Actions, and the worker base image
weekly.

## License

[Apache License 2.0](.LICENSE).
