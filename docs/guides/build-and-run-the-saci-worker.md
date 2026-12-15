# Build and run the Saci worker image

**You will:** build the worker image and run the bundled tests inside it.
**Time:** about 15 minutes. **Needs:** Podman.

The image extends `quay.io/orpiske/saci-worker:latest`. It adds Java 21 or
later, Maven, the OpenShift CLI with the `oc ols` plugin, and a copy of this
repository at `/opt/rhaf-portal-tests`. It keeps the Saci worker entry point and
runs with an arbitrary user ID in group 0, as OpenShift requires.

## Steps

1. Build the image from the repository root.

   ```sh
   podman build -f saci/Containerfile -t localhost/rhaf-portal-saci-worker:latest .
   ```

   To select an exact Saci base image, add
   `--build-arg SACI_IMAGE=<image>@sha256:<digest>`. Record the worker image
   digest with your test evidence.

2. Run the bundled tests. They need no Saci backend and no model provider.

   ```sh
   podman run --rm --user 123456:0 --entrypoint mvn \
     localhost/rhaf-portal-saci-worker:latest \
     --batch-mode --no-transfer-progress -f /opt/rhaf-portal-tests/pom.xml clean verify
   ```

3. Start the Quarkus fixture from a worker command when a plan needs it.

   ```sh
   java -jar /opt/rhaf-portal-tests/fixtures/fixture-quarkus-mcp-server/target/quarkus-app/quarkus-run.jar
   ```

4. Set the Saci setting `worker.image` to the image that you want to use. CI
   publishes `${CONTAINER_REGISTRY}/${CONTAINER_GROUP}/rhaf-portal-saci-worker`.
   See [CI workflows](../reference/ci-workflows.md).

## Check that it worked

Step 2 ends with `BUILD SUCCESS`. The bundled tests check the scaffold and the
Quarkus fixture. They do not qualify RHAF Portal behavior.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| Permission denied on `/workspace` | The user is not in group 0 | Use `--user <uid>:0`. |
| Base image pull fails | No access to the registry | Log in with `podman login quay.io`. |
| Build is slow | Dependencies download once | Run it again. Podman keeps the layers. |

## Next

- [Use the OpenShift Lightspeed CLI in the worker](use-the-openshift-lightspeed-cli.md)
- Saci plans are in `plans/`. The [Saci specification](https://raw.githubusercontent.com/orpiske/midnight-saci/refs/heads/main/docs/write-plans/write-a-test-plan.md) describes the format.
