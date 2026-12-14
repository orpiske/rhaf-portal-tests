# Saci worker image

This image extends `quay.io/orpiske/saci-worker:latest` with Java 21 or later,
Maven, the OpenShift CLI with the `oc ols` plugin, and the RHAF Portal tests
and MCP fixture at `/opt/rhaf-portal-tests`. It keeps the Saci worker entry
point and supports an arbitrary UID in group 0.

Build from the repository root:

```sh
podman build -f saci/Containerfile -t localhost/rhaf-portal-saci-worker:latest .
```

Use `--build-arg SACI_IMAGE=<image>@sha256:<digest>` to select an exact Saci
base image. Record the resulting worker image digest with test evidence.

Run the bundled deterministic tests without a Saci backend or model provider:

```sh
podman run --rm --user 123456:0 --entrypoint mvn \
  localhost/rhaf-portal-saci-worker:latest \
  --batch-mode --no-transfer-progress -f /opt/rhaf-portal-tests/pom.xml clean verify
```

Set Saci's `worker.image` to the published image. CI publishes
`${CONTAINER_REGISTRY}/${CONTAINER_GROUP}/rhaf-portal-saci-worker` using the
organization variables `CONTAINER_REGISTRY` and `CONTAINER_GROUP`. Pushes to
`main` that change the image inputs and manual runs on `main` build on native
Linux AMD64 and ARM64 runners. Both architectures must build and pass the
container smoke check before the workflow publishes `sha-<commit>` and
`latest` manifests. Registry credentials use the `QUAY_USERNAME` and
`QUAY_PASSWORD` GitHub secrets. Pull requests build and test without publishing.

The bundled tests validate the scaffold and controlled HTTP MCP fixture. They
do not qualify RHAF Portal behavior. To start the fixture from a worker command:

```sh
java -jar /opt/rhaf-portal-tests/fixtures/fixture-quarkus-mcp-server/target/quarkus-app/quarkus-run.jar
```

See the [fixture guide](../fixtures/fixture-quarkus-mcp-server/README.md) for configuration,
authentication, state reset, and lifecycle ownership. Product tests and Saci
plans can be added as RHAF Portal contracts become available.

## OpenShift Lightspeed CLI

If the Lightspeed service does not already have a route, create one from an
administrator terminal with access to the test cluster.

```sh
oc create route reencrypt lightspeed-app-server \
  --service=lightspeed-app-server --port=8443 -n openshift-lightspeed
```

In the worker, use a kubeconfig for the test cluster with permission to read
the route and query Lightspeed. Set the endpoint for the active context, then
send a test question.

```sh
ROUTE_HOST=$(oc get route lightspeed-app-server -n openshift-lightspeed -o jsonpath='{.spec.host}')
oc ols config set-endpoint "https://${ROUTE_HOST}"
oc ols ask "How many pods are in the openshift-lightspeed project?"
```
