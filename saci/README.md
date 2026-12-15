# Saci worker image

The image extends `quay.io/orpiske/saci-worker:latest` with Java 21 or later,
Maven, the OpenShift CLI with the `oc ols` plugin, and the RHAF Portal tests and
fixtures at `/opt/rhaf-portal-tests`. It keeps the Saci worker entry point and
supports an arbitrary user ID in group 0.

## Quick start

From the repository root:

```sh
podman build -f saci/Containerfile -t localhost/rhaf-portal-saci-worker:latest .
```

## Documentation

| Goal | Page |
| --- | --- |
| Build the image and run its bundled tests | [Build and run the Saci worker image](../docs/guides/build-and-run-the-saci-worker.md) |
| Query OpenShift Lightspeed from the worker | [Use the OpenShift Lightspeed CLI](../docs/guides/use-the-openshift-lightspeed-cli.md) |
| Publish the image from a fork | [Publish container images from a fork](../docs/guides/publish-images-from-a-fork.md) |
| Look up how CI builds and publishes it | [CI workflows](../docs/reference/ci-workflows.md) |

The bundled tests check the scaffold and the Quarkus fixture. They do not
qualify RHAF Portal behavior. Saci plans are in [`plans/`](../plans/).
