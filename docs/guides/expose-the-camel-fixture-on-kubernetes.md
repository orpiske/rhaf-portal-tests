# Expose the Camel Jolokia fixture on Kubernetes

**You will:** install the chart with your own host name and certificate, or reach it without an Ingress.
**Time:** about 5 minutes. **Needs:** Helm, `kubectl`, a cluster with an ingress controller.

The chart's Service exposes the MCP port 8779 only. The Ingress routes the
path `/mcp`. The MCP tools can read and write JVM state, so use a private
ingress or set access controls on the controller.

## Use your own host and certificate

1. Point a test host name at your ingress controller.
2. Create a TLS Secret for that host in the release namespace.
3. Install the chart.

   ```sh
   helm upgrade --install camel-jolokia fixtures/fixture-camel-jolokia/chart --wait \
     --set ingress.host=camel.example.test --set ingress.tlsSecretName=camel-tls
   ```

4. Check the endpoint. If the certificate uses a private CA, set
   `CURL_CA_BUNDLE` to the CA certificate file.

   ```sh
   fixtures/fixture-camel-jolokia/scripts/test-mcp.sh https://camel.example.test/mcp
   ```

## Reach it without an Ingress

1. Install the chart with the Ingress off.

   ```sh
   helm upgrade --install camel-jolokia fixtures/fixture-camel-jolokia/chart --wait \
     --set ingress.enabled=false
   ```

2. Forward the Service port.

   ```sh
   kubectl port-forward svc/camel-jolokia 8779:8779
   ```

3. In another terminal, run the check with its default URL.

   ```sh
   fixtures/fixture-camel-jolokia/scripts/test-mcp.sh
   ```

## Use a specific image

Set the Helm `image` value to the full image name and tag.

```sh
helm upgrade --install camel-jolokia fixtures/fixture-camel-jolokia/chart --wait \
  --set image=quay.io/<group>/rhaf-portal-tests-fixture-camel-jolokia:<tag>
```

For all chart values, see the [fixture reference](../reference/fixture-camel-jolokia.md#helm-values).

## Check that it worked

`test-mcp.sh` prints `<route MBean> is Started`.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `Set ingress.host to the test host name` | Ingress is on and no host is set | Add `--set ingress.host=<host>`. |
| TLS error from `curl` | Private CA | Set `CURL_CA_BUNDLE`. |
| `404` from the Ingress | Wrong path | Use the `/mcp` path. |

## Clean up

```sh
helm uninstall camel-jolokia
```
