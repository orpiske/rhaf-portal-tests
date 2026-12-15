# Use the OpenShift Lightspeed CLI in the worker

**You will:** ask OpenShift Lightspeed a question with `oc ols`.
**Time:** about 5 minutes. **Needs:** the [worker image](build-and-run-the-saci-worker.md),
a test cluster with the Lightspeed operator, and a kubeconfig that can read the
route and query Lightspeed.

## Steps

1. If the Lightspeed service has no route, create one from an administrator
   terminal with access to the test cluster.

   ```sh
   oc create route reencrypt lightspeed-app-server \
     --service=lightspeed-app-server --port=8443 -n openshift-lightspeed
   ```

2. In the worker, set the endpoint for the active context.

   ```sh
   ROUTE_HOST=$(oc get route lightspeed-app-server -n openshift-lightspeed -o jsonpath='{.spec.host}')
   oc ols config set-endpoint "https://${ROUTE_HOST}"
   ```

3. Send a test question.

   ```sh
   oc ols ask "How many pods are in the openshift-lightspeed project?"
   ```

## Check that it worked

The command prints an answer that names a pod count.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `routes.route.openshift.io "lightspeed-app-server" not found` | No route | Run step 1. |
| `Unauthorized` | The kubeconfig has no access | Use a context with permission to query Lightspeed. |
| Certificate error | Private CA | Trust the cluster CA in the worker. |
