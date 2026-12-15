# Deploy the Camel Jolokia fixture to Minikube

**You will:** build the fixture image, load it into Minikube and install it with Helm.
**Time:** about 10 minutes. **Needs:** Podman, Minikube with the Ingress addon,
Helm, `make`.

## Before you start

| Need | Check with |
| --- | --- |
| Minikube is running | `minikube status` |
| Ingress addon is on | `minikube addons enable ingress` |
| Helm is installed | `helm version` |
| Podman is installed | `podman --version` |

## Steps

1. Build, load and deploy the image. Run this from the repository root.

   ```sh
   make -C fixtures/fixture-camel-jolokia dev-minikube
   ```

   The command prints the MCP endpoint, for example
   `MCP endpoint: https://camel-jolokia.192.168.49.2.nip.io/mcp`.

2. Check the MCP endpoint with the URL from step 1. The deployment uses the
   ingress controller's default certificate. Use `CURL_CA_BUNDLE` or the
   script's endpoint argument as needed.

   ```sh
   fixtures/fixture-camel-jolokia/scripts/test-mcp.sh https://<host>/mcp
   ```

## Options

| Goal | Setting |
| --- | --- |
| Use another Minikube profile | `MINIKUBE_PROFILE=<profile>` |
| Use your own host name | `INGRESS_HOST=<host>` |
| Roll out a new build | Set a new tag in `LOCAL_IMAGE`, then run `make … dev-minikube`. |
| Build and load only | `make -C fixtures/fixture-camel-jolokia image-minikube` |
| Deploy an existing image only | `make -C fixtures/fixture-camel-jolokia deploy-minikube` |

See [Make targets](../reference/make-targets.md) for all targets.

## Check that it worked

```sh
kubectl get deploy,svc,ingress camel-jolokia
```

The deployment shows `1/1` ready. `test-mcp.sh` prints
`<route MBean> is Started`.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `ImagePullBackOff` | The image is not in Minikube | Run `make … image-minikube`. The chart uses `imagePullPolicy=Never`. |
| Host does not resolve | `nip.io` is blocked | Set `INGRESS_HOST` and add it to `/etc/hosts`. |
| `helm` times out | Pod is not ready | Run `kubectl logs deploy/camel-jolokia`. |

## Clean up

```sh
helm uninstall camel-jolokia
```

## Next

- [Use a custom host name or certificate](expose-the-camel-fixture-on-kubernetes.md)
- [Try a fixture with Portal](try-a-fixture-with-portal.md)
