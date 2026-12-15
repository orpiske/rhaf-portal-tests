# Deploy the Camel Jolokia fixture to OpenShift

**You will:** build the fixture image, push it to the cluster's registry and install it with Helm.
**Time:** about 10 minutes. **Needs:** Podman, `oc`, Helm, `make`.

## Before you start

| Need | Check with |
| --- | --- |
| You logged in with `oc login` as a user with an access token | `oc whoami -t` prints a token |
| You selected a project where you can push images | `oc project -q` |
| The integrated registry has an external route | `oc get route default-route -n openshift-image-registry` |

## Steps

1. Build, push and deploy. Run this from the repository root.

   ```sh
   make -C fixtures/fixture-camel-jolokia dev-openshift-local
   ```

   The script finds the registry's external host. It configures Helm to pull
   from the internal registry service. The command prints the MCP endpoint.

2. Check the endpoint with the URL from step 1.

   ```sh
   fixtures/fixture-camel-jolokia/scripts/test-mcp.sh https://<host>/mcp
   ```

## Options

| Goal | Setting |
| --- | --- |
| Use another registry host | `OPENSHIFT_REGISTRY=<host>` |
| Use another image tag | `OPENSHIFT_IMAGE_TAG=<tag>`. The default is `dev`. Set a new tag to roll out a new build. |
| Control TLS checks on push | `OPENSHIFT_TLS_VERIFY=auto`, `true` or `false` |
| Use another host name | `INGRESS_HOST=<host>` under the cluster apps domain |
| Push only | `make -C fixtures/fixture-camel-jolokia image-openshift` |
| Deploy an existing image only | `make -C fixtures/fixture-camel-jolokia deploy-openshift` |

`OPENSHIFT_TLS_VERIFY=auto` turns TLS verification off only for registries
under `*.apps-crc.testing` (OpenShift Local). Set it to `true` to verify that
certificate when your machine trusts it.

The deployment uses the default OpenShift ingress router and certificate.

## Check that it worked

```sh
oc get deploy,svc,ingress camel-jolokia
```

The deployment shows `1/1` ready. `test-mcp.sh` prints `<route MBean> is Started`.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `Set OPENSHIFT_REGISTRY to the existing registry host` | No `default-route` | Expose the registry route, or set `OPENSHIFT_REGISTRY`. |
| `x509` error on push | Untrusted registry certificate | Trust the certificate, or set `OPENSHIFT_TLS_VERIFY=false` for a test cluster. |
| `Select an OpenShift project with oc project` | No current project | Run `oc project <name>`. |
| `ImagePullBackOff` | Image missing or no pull access | Run `oc get is camel-jolokia`. Check project permissions. |

## Clean up

```sh
helm uninstall camel-jolokia --namespace "$(oc project -q)"
```

## Next

- [Use a custom host name or certificate](expose-the-camel-fixture-on-kubernetes.md)
- [Try a fixture with Portal](try-a-fixture-with-portal.md)
