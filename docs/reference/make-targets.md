# Make targets

The Camel Jolokia fixture has a `Makefile`. Run its targets from the repository
root with `make -C fixtures/fixture-camel-jolokia <target>`.

## Targets

| Target | What it does | Guide |
| --- | --- | --- |
| `image-local` (default) | Build the image with Podman as `$LOCAL_IMAGE`. | [Start the fixture](../guides/start-the-camel-jolokia-fixture.md) |
| `image-minikube` | Build the image, then load it into Minikube. | [Minikube](../guides/deploy-camel-fixture-to-minikube.md) |
| `deploy-minikube` | Install the chart in Minikube with an existing image. | [Minikube](../guides/deploy-camel-fixture-to-minikube.md) |
| `dev-minikube` | `image-minikube`, then `deploy-minikube`. | [Minikube](../guides/deploy-camel-fixture-to-minikube.md) |
| `image-openshift` | Build the image and push it to the OpenShift registry. | [OpenShift](../guides/deploy-camel-fixture-to-openshift.md) |
| `deploy-openshift` | Install the chart in the current OpenShift project. | [OpenShift](../guides/deploy-camel-fixture-to-openshift.md) |
| `dev-openshift-local` | `image-openshift`, then `deploy-openshift`. | [OpenShift](../guides/deploy-camel-fixture-to-openshift.md) |

## Variables

| Variable | Default | Used by | Meaning |
| --- | --- | --- | --- |
| `LOCAL_IMAGE` | `localhost/camel-jolokia:latest` | Local, Minikube | Image name and tag |
| `MINIKUBE_PROFILE` | `minikube` | Minikube | Minikube profile |
| `INGRESS_HOST` | empty | Minikube, OpenShift | Ingress host name. Empty chooses a default. |
| `OPENSHIFT_REGISTRY` | empty | OpenShift | Registry host. Empty finds the `default-route`. |
| `OPENSHIFT_IMAGE_TAG` | `dev` | OpenShift | Image tag |
| `OPENSHIFT_TLS_VERIFY` | `auto` | OpenShift | `auto`, `true` or `false`. `auto` turns verification off only for `*.apps-crc.testing`. |

The targets call `scripts/minikube.sh` and `scripts/openshift.sh`. Both scripts
need Helm. The OpenShift script needs `oc`. The Minikube script needs `minikube`.
