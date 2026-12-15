# Publish container images from a fork

**You will:** make GitHub Actions in your fork publish the fixture and worker images.
**Time:** about 10 minutes. **Needs:** a fork of this repository and a Quay account
(or another registry) with push access.

## What gets published

| Image | Default name |
| --- | --- |
| Quarkus MCP fixture | `quay.io/rhaf-ai/rhaf-portal-tests-fixture-quarkus-mcp-server` |
| Camel Jolokia fixture | `quay.io/rhaf-ai/rhaf-portal-tests-fixture-camel-jolokia` |
| Saci worker | `${CONTAINER_REGISTRY}/${CONTAINER_GROUP}/rhaf-portal-saci-worker` |

Each image gets the tags `latest` and `sha-<commit>`, as one multi-platform
manifest for `linux/amd64` and `linux/arm64`. A push to `main` publishes.
Pull requests build and test but do not publish.

## Steps

1. In your fork, open **Settings → Environments** and create an environment named `publish`.
2. In the `publish` environment, add the secrets `QUAY_USERNAME` and `QUAY_PASSWORD`.
   The workflows publish only when both secrets are set.
3. Open **Settings → Secrets and variables → Actions → Variables** and add:

   | Variable | Value | Default |
   | --- | --- | --- |
   | `CONTAINER_REGISTRY` | Registry host, for example `quay.io` | `quay.io` for the fixtures. **No default for the Saci worker.** |
   | `CONTAINER_GROUP` | Namespace in the registry, for example `orpiske` | The repository owner for the fixtures. **No default for the Saci worker.** |

   Set both variables. The Saci worker workflow needs them.

4. Push a commit to `main` that changes the files of the image. Each workflow
   runs only for its own paths. See [CI workflows](../reference/ci-workflows.md).

   To start a workflow without a change, open **Actions**, select the workflow,
   and choose **Run workflow** on `main`.

## Check that it worked

- The workflow run shows green `build` and `publish` jobs.
- The registry lists the tags `latest` and `sha-<commit>` for the image.
- Verify the platforms.

  ```sh
  docker buildx imagetools inspect quay.io/<group>/rhaf-portal-tests-fixture-camel-jolokia:latest
  ```

  The output lists `linux/amd64` and `linux/arm64`.

## Use the image

To deploy the fork's Camel image, set the Helm `image` value to its full name
and tag. See [Expose the fixture on Kubernetes](expose-the-camel-fixture-on-kubernetes.md#use-a-specific-image).

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| The run is green but nothing is pushed | A secret is missing, or the branch is not `main` | Set both secrets in the `publish` environment. Run on `main`. |
| Login step is skipped | `QUAY_USERNAME` or `QUAY_PASSWORD` is empty | Check the environment secrets. |
| Image name starts with `//` or `/` (Saci worker) | `CONTAINER_REGISTRY` or `CONTAINER_GROUP` is not set | Set both variables. |
| `denied` on push | The account cannot push to that group | Create the repository in the registry or fix permissions. |
