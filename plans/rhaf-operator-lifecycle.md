# Test Plan: RHAF operator lifecycle on OpenShift

## Overview

Check singleton installation, Core rollout order, invalid references, and
registration ownership on a dedicated OpenShift cluster.

## Prerequisites

- Reserve an empty OpenShift cluster for this run. Run one qualification job
  at a time. Set `RHAF_LIFECYCLE_DEDICATED_CLUSTER=yes` and use a dedicated
  kubeconfig. Set `OPENSHIFT_API_URL` and pass `OPENSHIFT_SA_TOKEN` as a secret.
- Use Bash, `oc`, Helm, and `jq`. Provide a local chart archive as
  `RHAF_CHART`. Record its source commit and archive SHA-256. An administrator
  must apply its CRDs before the race. Use the chart with the fixed singleton
  binding `rhaf-portal-operator.rhaf.ai.redhat.com` and API
  `rhaf.ai.redhat.com/v1alpha1`.
- Use the [test runner setup guide](setup/service-account-setup.md). The
  runner also needs access to RHAF custom resources, leases, and admission
  policies and bindings. Grant the permissions in the candidate chart's RBAC
  or the corresponding `bind` and `escalate` permissions.
- Set `RHAF_OPERATOR_IMAGE`, `RHAF_CORE_IMAGE`, and `RHAF_FIXTURE_IMAGE` to
  pullable image references with SHA-256 digests. Use the
  [controlled HTTP MCP fixture](../fixtures/fixture-quarkus-mcp-server/README.md) with
  `curl` available in its container. Set `RHAF_STORAGE_CLASS` to the target
  storage class.
- Use Saci's shared Bash session. For a manual run, source each block in
  order in one Bash session. Keep the run ID, command results, and cleanup
  result. Verify cleanup after a failure or cancellation. Use Phase 6
  manually if the run lost its shell session.

## Phase 1: Preparation

### Step 1.1: Log in as the test runner

Follow [common/openshift-login.md](common/openshift-login.md).

**Expected result:**

- The login procedure passes.

### Step 1.2: Check the cluster

```bash run
set -o pipefail
[[ ${RHAF_LIFECYCLE_DEDICATED_CLUSTER:-} == yes ]] || return 1
[[ $(oc whoami --show-server) == "${OPENSHIFT_API_URL:?}" ]] || return 1
[[ $(oc whoami) == "system:serviceaccount:${RHAF_PORTAL_SA_NAMESPACE:-rhaf-portal-test-infra}:rhaf-portal-test-runner" ]] || return 1
[[ -r ${RHAF_CHART:?} && -n ${RHAF_STORAGE_CLASS:?} ]] || return 1
for image in "${RHAF_OPERATOR_IMAGE:?}" "${RHAF_CORE_IMAGE:?}" "${RHAF_FIXTURE_IMAGE:?}"; do
  [[ $image =~ ^[^[:space:]]+@sha256:[0-9a-f]{64}$ ]] || return 1
done
release=rhaf-portal-operator
binding=rhaf-portal-operator.rhaf.ai.redhat.com
policy=singleton.rhaf.ai.redhat.com
operator_selector=app.kubernetes.io/name=$release
core_selector=app.kubernetes.io/name=rhaf-portal-core,app.kubernetes.io/component=core
oc get deployment -A -l "$operator_selector" -o json | jq -e '.items == []' || return 1
oc get rhafcore -o json | jq -e '.items == []' || return 1
oc get rhafmcp -A -o json | jq -e '.items == []' || return 1
for object in "clusterrolebinding/$binding" "validatingadmissionpolicy/$policy" "validatingadmissionpolicybinding/$policy"; do
  existing=$(oc get "$object" --ignore-not-found -o name) || return 1
  [[ -z $existing ]] || return 1
done
```

**Expected result:**

- The runner is on the reserved cluster. No operator installation or RHAF
  declarations exist.

## Phase 2: Singleton reservation

### Test 2.1: Race two chart installations

```bash run
run=rhaf-lc-$(date +%s)-$RANDOM
first=$run-a
second=$run-b
printf 'Run ID: %s\n' "$run"
for project in "$first" "$second"; do
  oc create namespace "$project" --dry-run=client -o json |
    jq --arg run "$run" '.metadata.labels["rhaf.ai.redhat.com/qualification-run"] = $run' |
    oc create -f - || return 1
done
helm install "$release" "$RHAF_CHART" -n "$first" --skip-crds --wait --timeout=75s --set-string "image=$RHAF_OPERATOR_IMAGE" &
first_install=$!
helm install "$release" "$RHAF_CHART" -n "$second" --skip-crds --wait --timeout=75s --set-string "image=$RHAF_OPERATOR_IMAGE" &
second_install=$!
first_status=0; wait "$first_install" || first_status=$?
second_status=0; wait "$second_install" || second_status=$?
if (( first_status == 0 && second_status != 0 )); then winner=$first; loser=$second
elif (( second_status == 0 && first_status != 0 )); then winner=$second; loser=$first
else return 1
fi
oc get deployment -A -l "$operator_selector" -o json | jq -e --arg winner "$winner" '
  (.items | length) == 1 and .items[0].metadata.namespace == $winner and .items[0].status.availableReplicas == 1
'
```

**Expected result:**

- One Helm install succeeds and one operator Deployment is available.

### Test 2.2: Exercise admission independently

A rejected install alone does not prove that admission protects the winner.

```bash run
reservation=$(oc get clusterrolebinding "$binding" -o json | jq -ecS '{uid: .metadata.uid, roleRef, subjects}') || return 1
jq -e --arg role "$release.$winner" '.roleRef.name == $role' <<<"$reservation" || return 1
if denial=$(oc -n "$loser" create deployment forbidden --image="$RHAF_OPERATOR_IMAGE" --dry-run=client -o json |
  jq '.metadata.labels["app.kubernetes.io/name"] = "rhaf-portal-operator"' |
  oc create --dry-run=server -f - 2>&1); then
  return 1
fi
printf '%s\n' "$denial"
[[ $denial == *"$policy"* ]] || return 1
after_denial=$(oc get clusterrolebinding "$binding" -o json | jq -ecS '{uid: .metadata.uid, roleRef, subjects}') || return 1
[[ $after_denial == "$reservation" ]]
```

**Expected result:**

- The singleton policy denies the dry-run request and the reservation is unchanged.

### Test 2.3: Create competing Core declarations

```bash run
snapshot() {
  oc -n "$winner" get deployment/rhaf-core service/rhaf-core-management service/rhaf-core-mcp -o json |
    jq -ecS '[.items[] | {name: .metadata.name, uid: .metadata.uid, owners: .metadata.ownerReferences, spec}]'
}
oc -n "$winner" create configmap bootstrap --from-literal='wanaku.yaml={}' || return 1
for name in "$first" "$second"; do
  jq -n --arg name "$name" --arg run "$run" --arg image "$RHAF_CORE_IMAGE" --arg storage "$RHAF_STORAGE_CLASS" '{
    apiVersion: "rhaf.ai.redhat.com/v1alpha1", kind: "RHAFPortalCore",
    metadata: {name: $name, labels: {"rhaf.ai.redhat.com/qualification-run": $run}},
    spec: {image: $image, storage: {storageClassName: $storage},
      management: {port: 8080, ingress: {enabled: false}}, mcp: {port: 8081, ingress: {enabled: false}},
      wanakuConfig: {configMapRef: {name: "bootstrap", key: "wanaku.yaml"}}}
  }' | oc create -f - || return 1
  if [[ $name == "$first" ]]; then
    oc wait --for=condition=CoreAvailable rhafcore/"$first" --timeout=65s || return 1
    baseline=$(snapshot) || return 1
  fi
done
oc wait --for='jsonpath={.status.conditions[?(@.type=="ConfigValid")].reason}=DuplicateInstallation' rhafcore/"$second" --timeout=25s || return 1
[[ $(snapshot) == "$baseline" ]]
```

**Expected result:**

- The second Core reports `DuplicateInstallation`. The first Core's
  Deployment and Services have the same identities, owners, and specs.

## Phase 3: Core rollout

### Step 3.1: Deploy the fixture and register it manually

```bash run
oc -n "$winner" create deployment fixture --image="$RHAF_FIXTURE_IMAGE" --port=8181 --dry-run=client -o json |
  jq '.spec.template.spec.containers[0] += {
    env: [{name: "QUARKUS_HTTP_HOST", value: "0.0.0.0"}],
    readinessProbe: {httpGet: {path: "/health", port: 8181}}
  }' | oc -n "$winner" create -f - || return 1
oc -n "$winner" expose deployment fixture --port=8181 || return 1
oc -n "$winner" rollout status deployment/fixture --timeout=60s || return 1
probe() {
  oc -n "$winner" exec deployment/fixture -- curl -fsS --max-time 8 "$@"
}
fixture_url=http://fixture.$winner.svc:8181/mcp
probe http://fixture:8181/health | jq -e '.status == "UP"' || return 1
forward_api=http://rhaf-core-management:8080/api/rhaf/v1/forwards
payload=$(jq -nc --arg address "$fixture_url" '{
  name: "fixture", address: $address, namespaceBase: "fixture", labels: {qualification: "manual"}
}') || return 1
probe "$forward_api" -H 'Content-Type: application/json' --data "$payload"
```

**Expected result:**

- The fixture is reachable through its Service. Core assigns the manual
  registration an opaque ID.

### Step 3.2: Record identity and exercise MCP

```bash run
registration() {
  probe "$forward_api/fixture" | jq -ecS '.data | select(.state == "active" and (.registrationId | length > 0)) |
    {registrationId, state, name, address, namespaceBase, labels, credentialBindings}'
}
mcp_post() {
  probe http://rhaf-core-mcp:8081/fixture-all/mcp -H 'Content-Type: application/json' \
    -H 'Accept: application/json, text/event-stream' -H 'MCP-Protocol-Version: 2025-03-26' "$@"
}
tool_call() {
  mcp_post --data '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"qualification","version":"1"}}}' |
    jq -e '.id == 1 and .result.protocolVersion == "2025-03-26"' || return 1
  [[ $(mcp_post -o /dev/null -w '%{http_code}' --data '{"jsonrpc":"2.0","method":"notifications/initialized"}') == 202 ]] || return 1
  mcp_post --data '{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"read_state","arguments":{"target":"qualification"}}}' |
    jq -e '.id == 2 and (.error | not) and (.result | type == "object") and (.result.isError != true)'
}
claim() {
  oc -n "$winner" get pvc rhaf-core-data -o json |
    jq -ec 'select(.status.phase == "Bound") | {uid: .metadata.uid, volume: .spec.volumeName}'
}
original_registration=$(registration) || return 1
original_claim=$(claim) || return 1
printf '%s\n' "$original_registration" "$original_claim"
tool_call
```

**Expected result:**

- The Core Services return an active registration and a successful fixture
  call. The PVC is bound.

### Test 3.3: Watch Core Pods during a configuration change

```bash run
oc -n "$winner" get deployment rhaf-core -o json |
  jq -e '.spec.strategy.type == "Recreate" and .spec.replicas == 1' || return 1
old_pod=$(oc -n "$winner" get pods -l "$core_selector" -o json |
  jq -er 'select(.items | length == 1) | .items[0].metadata.uid') || return 1
watch_log=$(mktemp) || return 1
oc -n "$winner" get pods -l "$core_selector" --watch --output-watch-events -o json --request-timeout=100s |
  jq --unbuffered -c '{uid: .object.metadata.uid, deleting: .object.metadata.deletionTimestamp,
    core: ([.object.status.containerStatuses[]? | select(.name == "core") | .state] | first // {})}' >"$watch_log" &
watch_pid=$!
deadline=$((SECONDS + 15))
until jq -e --arg old "$old_pod" 'select(.uid == $old and .core.running)' "$watch_log" >/dev/null; do
  (( SECONDS < deadline )) || return 1
  sleep 1
done
old_generation=$(oc -n "$winner" get deployment rhaf-core -o jsonpath='{.metadata.generation}') || return 1
oc -n "$winner" patch configmap bootstrap --type=merge -p '{"data":{"wanaku.yaml":"# qualification rollout\n{}"}}' || return 1
deadline=$((SECONDS + 25))
until [[ $(oc -n "$winner" get deployment rhaf-core -o jsonpath='{.metadata.generation}') -gt $old_generation ]]; do
  (( SECONDS < deadline )) || return 1
  sleep 1
done
oc -n "$winner" rollout status deployment/rhaf-core --timeout=50s
```

**Expected result:**

- The watch sees the running Pod before the update. The effective
  configuration change causes a new Deployment generation and a successful rollout.

### Test 3.4: Check ordering and state after the rollout

```bash run
new_pod=$(oc -n "$winner" get pods -l "$core_selector" -o json |
  jq -er 'select(.items | length == 1) | .items[0].metadata.uid') || return 1
[[ $new_pod != "$old_pod" ]] || return 1
deadline=$((SECONDS + 8))
until jq -e --arg new "$new_pod" 'select(.uid == $new and .core.running)' "$watch_log" >/dev/null; do
  (( SECONDS < deadline )) || return 1
  sleep 1
done
kill "$watch_pid" 2>/dev/null || true
cat "$watch_log"
printf 'Previous Pod UID: %s\nReplacement Pod UID: %s\n' "$old_pod" "$new_pod"
[[ $(claim) == "$original_claim" && $(registration) == "$original_registration" ]] || return 1
tool_call
```

**Expected result:**

- The watch shows only the previous and replacement Pod UIDs. It shows
  the previous Pod terminating, then the old container's termination event,
  then the new container's running event. The old `finishedAt` is at or
  before the new `startedAt`. A missing termination event is inconclusive.
- The PVC binding and registration are unchanged. The fixture call succeeds.

## Phase 4: Invalid configuration

### Test 4.1: Set a missing ConfigMap and change the management port

```bash run
valid_workload=$(snapshot) || return 1
generation=$(oc patch rhafcore "$first" --type=merge \
  -p '{"spec":{"management":{"port":9080},"wanakuConfig":{"configMapRef":{"name":"nonexistent"}}}}' \
  -o jsonpath='{.metadata.generation}') || return 1
oc wait --for="jsonpath={.status.observedGeneration}=$generation" rhafcore/"$first" --timeout=25s || return 1
oc get rhafcore "$first" -o json | jq '.status.conditions[] | select(.type == "ConfigValid")'
```

```bash run
diff -u <(printf '%s\n' "$valid_workload") <(snapshot)
```

```bash run
registration
```

```bash run
tool_call
```

**Expected result:**

- The current generation reports `ConfigValid=False` with reason
  `ConfigMapNotFound`. The diff is empty. The registration matches the one
  recorded in Step 3.2 and the fixture call succeeds.

### Test 4.2: Restore the map, then set a missing key

```bash run
oc patch rhafcore "$first" --type=merge \
  -p '{"spec":{"management":{"port":8080},"wanakuConfig":{"configMapRef":{"name":"bootstrap","key":"wanaku.yaml"}}}}' || return 1
oc wait --for=condition=ConfigValid rhafcore/"$first" --timeout=25s || return 1
generation=$(oc patch rhafcore "$first" --type=merge \
  -p '{"spec":{"management":{"port":9080},"wanakuConfig":{"configMapRef":{"key":"nonexistent"}}}}' \
  -o jsonpath='{.metadata.generation}') || return 1
oc wait --for="jsonpath={.status.observedGeneration}=$generation" rhafcore/"$first" --timeout=25s || return 1
oc get rhafcore "$first" -o json | jq '.status.conditions[] | select(.type == "ConfigValid")'
```

```bash run
diff -u <(printf '%s\n' "$valid_workload") <(snapshot)
```

```bash run
registration
```

```bash run
tool_call
```

**Expected result:**

- The valid reference reconciles. The current generation then reports
  `ConfigValid=False` with reason `ConfigMapKeyNotFound`. The diff is empty,
  the registration is unchanged, and the fixture call succeeds.

### Step 4.3: Restore the valid reference

```bash run
oc patch rhafcore "$first" --type=merge \
  -p '{"spec":{"management":{"port":8080},"wanakuConfig":{"configMapRef":{"name":"bootstrap","key":"wanaku.yaml"}}}}' &&
oc wait --for=condition=ConfigValid rhafcore/"$first" --timeout=25s &&
diff -u <(printf '%s\n' "$valid_workload") <(snapshot)
```

**Expected result:**

- The Core configuration is valid again. The diff is empty.

## Phase 5: Registration ownership

### Test 5.1: Attempt a same-name declarative takeover

```bash run
jq -n --arg address "$fixture_url" '{
  apiVersion: "rhaf.ai.redhat.com/v1alpha1", kind: "RHAFMCPServer",
  metadata: {name: "fixture"},
  spec: {address: $address, namespaceBase: "fixture", labels: {qualification: "declarative"}}
}' | oc -n "$winner" create -f - || return 1
oc -n "$winner" wait --for='jsonpath={.status.conditions[?(@.type=="Registered")].reason}=RegistrationConflict' \
  rhafmcp/fixture --timeout=40s || return 1
oc -n "$winner" get rhafmcp fixture -o json |
  jq -e 'any(.status.conditions[]; .type == "Registered" and .status == "False")' || return 1
[[ $(registration) == "$original_registration" ]] || return 1
tool_call
```

**Expected result:**

- The operator reports an ownership conflict. The original registration and
  its configuration are unchanged. The fixture still responds.

## Phase 6: Cleanup

### Step 6.1: Remove the test declarations

On a failed or canceled run, use the recorded run ID and set `first` and
`second` to its `-a` and `-b` names. Determine `winner` from the Deployment
listed by `oc get deployment -A -l app.kubernetes.io/name=rhaf-portal-operator`.
If the shell session was lost, verify the target URL and runner identity
with `oc whoami` and `oc whoami --show-server`. Set `release`, `binding`,
and `policy` to the values in Step 1.2. Wait for both
Helm commands to exit before cleanup.

```bash run
[[ -n ${run:-} ]] || return 0
if [[ -n ${watch_pid:-} ]]; then kill "$watch_pid" 2>/dev/null || true; fi
if [[ -n ${winner:-} ]]; then
  label=$(oc get namespace "$winner" -o json | jq -r '.metadata.labels["rhaf.ai.redhat.com/qualification-run"]') || return 1
  [[ $label == "${run:?}" ]] || return 1
  oc -n "$winner" delete rhafmcp/fixture --ignore-not-found --timeout=25s || return 1
fi
oc delete rhafcore -l "rhaf.ai.redhat.com/qualification-run=${run:?}" --timeout=45s
```

**Expected result:**

- The run's endpoint and Core declarations are gone. If removal stalls,
  inspect the finalizers and keep the cluster reserved for cleanup.

### Step 6.2: Remove the chart resources and projects

The failed release can list objects owned by the successful release. Check the
Helm annotations before deleting cluster-scoped objects. Leave the
administrator's CRDs installed.

```bash run
[[ -n ${run:-} ]] || return 0
for project in "${first:?}" "${second:?}"; do
  label=$(oc get namespace "$project" --ignore-not-found -o json | jq -r '.metadata.labels["rhaf.ai.redhat.com/qualification-run"]') || return 1
  [[ -z $label ]] && continue
  [[ $label == "${run:?}" ]] || return 1
  oc -n "$project" delete deployment "$release" --ignore-not-found --timeout=20s || return 1
done
for object in "validatingadmissionpolicybinding/$policy" "validatingadmissionpolicy/$policy" "clusterrolebinding/$binding" "clusterrole/$release.$first" "clusterrole/$release.$second"; do
  owner=$(oc get "$object" --ignore-not-found -o json |
    jq -r --arg release "$release" 'select(.metadata.annotations["meta.helm.sh/release-name"] == $release) |
      .metadata.annotations["meta.helm.sh/release-namespace"]') || return 1
  if [[ $owner == "$first" || $owner == "$second" ]]; then
    oc delete "$object" --wait=false || return 1
  else
    existing=$(oc get "$object" --ignore-not-found -o name) || return 1
    [[ -z $existing ]] || { printf 'Review ownership of %s\n' "$object"; return 1; }
  fi
done
oc delete namespace -l "rhaf.ai.redhat.com/qualification-run=$run" --timeout=50s
```

**Expected result:**

- The run's projects and chart resources are gone. Record any remaining
  resources and finish cleanup before starting another qualification.

## Remaining qualification cases

| Case | Required evidence |
| --- | --- |
| Packaging and permissions | Portal assets, durable writes on the target storage class, and operator service account permissions. Check trusted port-forward, unprivileged denial, and optional Lightspeed RBAC. See [operator packaging](https://github.com/rhaf-ai/rhaf-portal-operator/issues/8) and [Core packaging](https://github.com/rhaf-ai/rhaf-portal-core/issues/25). |
| Reservation and invalid startup | Duplicate Core stays rejected while the winner is unavailable. Initial missing and malformed bootstrap configuration fail safely. |
| Ownership | A declaration with an old Core UID or mismatched source UID cannot change an existing registration. |
| Secret rotation | A synthetic credential rotation on a trusted HTTPS fixture rolls out in order. The new credential works, the old one fails, and the registration ID stays stable. Unrelated keys and metadata leave the Pod UID unchanged. See [operator Secret rotation](https://github.com/rhaf-ai/rhaf-portal-operator/issues/7). |
| Endpoint deletion | The finalizer survives when Core is unreachable and clears after durable cleanup or a completion-confirmed RHAF 404. Exercise pending 202, timeout, persistence failure, ownership conflict, and unrelated 404. Check unrelated resources and Lightspeed cleanup. See [endpoint deletion](https://github.com/rhaf-ai/rhaf-portal-operator/issues/10). |
| Core retention and recovery | Core stops before reservation release. PVC binding, endpoint UIDs, administrator inputs, user metadata, and the optional Lightspeed ledger survive. Metadata-only adoption keeps a durable registration ID and rejects wrong identities, an active old Core, and explicit registrations. See [operator retention](https://github.com/rhaf-ai/rhaf-portal-operator/issues/11) and [Core adoption](https://github.com/rhaf-ai/rhaf-portal-core/issues/27). |

Keep the OpenShift version, candidate revisions and digests, storage class,
and supported recovery command with the evidence. Keep credentials out of
the evidence. Record missing prerequisites and infrastructure failures
separately from product failures.
