# Test Plan: RHAF operator lifecycle on OpenShift

## Overview

Race two operator installations. Check that only one Core owns the deployment.
Observe the order of Core termination and startup during a configuration
change. Check that an invalid reference leaves the previous runtime usable.
Check that a Core registration created outside the operator is not taken over.

## Prerequisites

- Use a dedicated, empty OpenShift test cluster. Run only one qualification
  job at a time on this cluster. Supply the expected server URL in
  `OPENSHIFT_API_URL`. Set `RHAF_LIFECYCLE_DEDICATED_CLUSTER=yes` only after
  reserving the cluster for this run.
- Supply the service account token through `OPENSHIFT_SA_TOKEN`. The runner
  needs the permissions in the [service account setup guide](setup/service-account-setup.md)
  and permission to manage the candidate chart's admission policies and
  bindings, leases, and RHAF custom resources, and to create pod port-forwards.
  The runner needs the permissions granted by the chart's RBAC, or specific
  `bind` and `escalate` permissions for the candidate roles.
  An administrator must install the candidate chart's CRDs before the run.
  Use `oc auth can-i` to check access against the rendered chart and the
  target cluster. The default runner role does not include all these verbs.
- The worker must have Bash 4.4 or later, `oc`, Helm, `curl`, `jq`, `awk`, and
  `sha256sum`. Provide the URL and SHA-256 of an immutable operator chart
  archive in `RHAF_CHART_URL` and `RHAF_CHART_SHA256`. Record its source
  revision in `RHAF_CHART_REVISION` as a full Git commit SHA. The chart must
  use the fixed singleton binding `rhaf-portal-operator.rhaf.ai.redhat.com`
  and the Core API `rhaf.ai.redhat.com/v1alpha1`.
- Supply digest-pinned pull references in `RHAF_OPERATOR_IMAGE`,
  `RHAF_CORE_IMAGE`, and `RHAF_FIXTURE_IMAGE`. Build the fixture from
  [the controlled HTTP MCP server](../fixtures/test-mcp-server/README.md).
  Set `RHAF_STORAGE_CLASS` to the target storage class. All images must be
  pullable by the new projects. The fixture image must include `curl` so its
  Pod can probe the two Core Services over the cluster network.
- Set the Saci command timeout to at least 30 minutes for the lifecycle
  block, including cleanup. Run that block as a single operation. For a
  manual run, execute the same blocks in order in a Bash session with a
  dedicated kubeconfig. Keep the reported run ID and command output.

## Phase 1: OpenShift login

### Step 1.1: Log in as the test runner

Follow [common/openshift-login.md](common/openshift-login.md).

**Expected result**

- The login procedure passes.

## Phase 2: Run the lifecycle checks

### Test 2.1: Qualify the installation and Core lifecycle

```bash run
(
  set -euo pipefail
  (( BASH_VERSINFO[0] > 4 || (BASH_VERSINFO[0] == 4 && BASH_VERSINFO[1] >= 4) ))
  : "${OPENSHIFT_API_URL:?Set OPENSHIFT_API_URL}"
  : "${RHAF_CHART_URL:?Set RHAF_CHART_URL}" "${RHAF_CHART_SHA256:?Set RHAF_CHART_SHA256}"
  : "${RHAF_CHART_REVISION:?Set RHAF_CHART_REVISION}" "${RHAF_STORAGE_CLASS:?Set RHAF_STORAGE_CLASS}"
  : "${RHAF_OPERATOR_IMAGE:?Set RHAF_OPERATOR_IMAGE}" "${RHAF_CORE_IMAGE:?Set RHAF_CORE_IMAGE}"
  : "${RHAF_FIXTURE_IMAGE:?Set RHAF_FIXTURE_IMAGE}"
  [[ ${RHAF_LIFECYCLE_DEDICATED_CLUSTER:-} == yes ]]
  [[ $(oc whoami --show-server) == "$OPENSHIFT_API_URL" ]]
  [[ $(oc whoami) == "system:serviceaccount:${RHAF_PORTAL_SA_NAMESPACE:-rhaf-portal-test-infra}:rhaf-portal-test-runner" ]]
  [[ $RHAF_CHART_REVISION =~ ^[0-9a-f]{40}$ && $RHAF_CHART_SHA256 =~ ^[0-9a-f]{64}$ ]]
  for image in "$RHAF_OPERATOR_IMAGE" "$RHAF_CORE_IMAGE" "$RHAF_FIXTURE_IMAGE"; do
    [[ $image =~ ^[^[:space:]]+@sha256:[0-9a-f]{64}$ ]]
  done

  evidence=$(mktemp -d)
  run=rhaf-lc-$(date +%s)-${RANDOM}
  release=rhaf-portal-operator
  binding=rhaf-portal-operator.rhaf.ai.redhat.com
  policy=singleton.rhaf.ai.redhat.com
  operator_selector=app.kubernetes.io/name=rhaf-portal-operator
  core_selector=app.kubernetes.io/name=rhaf-portal-core,app.kubernetes.io/component=core
  core_kind=rhafportalcores.rhaf.ai.redhat.com
  endpoint_kind=rhafmcpservers.rhaf.ai.redhat.com
  first=$run-a
  second=$run-b
  winner=
  created_namespaces=()
  created_cores=()
  watch_pid=
  first_install=
  second_install=
  forward_pid=
  stage=preflight

  kube() {
    oc --request-timeout=15s "$@"
  }

  # Delete cluster objects only if the candidate release in one of our
  # newly created namespaces owns them. A failed Helm release can contain
  # manifests for objects created by the successful release.
  cleanup_chart_object() {
    local object=$1 name=$2 resource namespace
    resource=$(kube get "$object" "$name" --ignore-not-found -o json) || return 1
    if [[ -z $resource ]]; then
      return
    fi
    for namespace in "${created_namespaces[@]}"; do
      if jq -e --arg release "$release" --arg namespace "$namespace" '
        .metadata.annotations["meta.helm.sh/release-name"] == $release and
        .metadata.annotations["meta.helm.sh/release-namespace"] == $namespace
      ' <<<"$resource" >/dev/null; then
        kube delete "$object" "$name" --ignore-not-found --wait=false
        return
      fi
    done
    printf 'Cleanup blocked by unexpected ownership of %s/%s\n' "$object" "$name" >&2
    return 1
  }

  cleanup() {
    local result=$? failed=0 namespace name
    trap - EXIT INT TERM
    set +e
    if (( result != 0 )); then
      printf 'FAIL: %s (exit %s) in run %s\n' "$stage" "$result" "$run" >&2
      if [[ -n $winner ]]; then
        kube -n "$winner" get events --sort-by=.metadata.creationTimestamp
        kube get "$core_kind" "$first" "$second" --ignore-not-found -o json |
          jq -c '.items[]? | {name: .metadata.name, status}'
      fi
    fi
    for name in "$first_install" "$second_install"; do
      if [[ -n $name ]]; then
        kill "$name" 2>/dev/null
        wait "$name" 2>/dev/null
      fi
    done
    if [[ -n $watch_pid ]]; then kill "$watch_pid" 2>/dev/null; fi
    if [[ -n $forward_pid ]]; then kill "$forward_pid" 2>/dev/null; fi
    if [[ -n $winner ]]; then
      kube -n "$winner" delete "$endpoint_kind" fixture --ignore-not-found --timeout=45s || failed=1
    fi
    for name in "${created_cores[@]}"; do
      kube delete "$core_kind" "$name" --ignore-not-found --timeout=45s || failed=1
    done
    if (( ${#created_namespaces[@]} > 0 )); then
      for namespace in "${created_namespaces[@]}"; do
        kube -n "$namespace" delete deployment "$release" --ignore-not-found --timeout=45s || failed=1
      done
      cleanup_chart_object validatingadmissionpolicybinding "$policy" || failed=1
      cleanup_chart_object validatingadmissionpolicy "$policy" || failed=1
      cleanup_chart_object clusterrolebinding "$binding" || failed=1
      for namespace in "${created_namespaces[@]}"; do
        cleanup_chart_object clusterrole "$release.$namespace" || failed=1
        kube delete namespace "$namespace" --timeout=60s || failed=1
      done
    fi
    rm -rf "$evidence"
    printf 'Run %s cleanup result: %s\n' "$run" "$failed"
    if (( result != 0 )); then exit "$result"; fi
    exit "$failed"
  }
  trap cleanup EXIT
  trap 'exit 130' INT
  trap 'exit 143' TERM

  printf 'Run %s; chart revision %s, archive SHA-256 %s\n' "$run" "$RHAF_CHART_REVISION" "$RHAF_CHART_SHA256"
  printf 'Operator %s\nCore %s\nFixture %s\nStorage class %s\n' \
    "$RHAF_OPERATOR_IMAGE" "$RHAF_CORE_IMAGE" "$RHAF_FIXTURE_IMAGE" "$RHAF_STORAGE_CLASS"
  curl --fail --silent --show-error --location --max-time 60 "$RHAF_CHART_URL" -o "$evidence/operator.tgz"
  printf '%s  %s\n' "$RHAF_CHART_SHA256" "$evidence/operator.tgz" | sha256sum --check -
  kube get "$core_kind" -o json | jq -e '.items | length == 0'
  kube get "$endpoint_kind" -A -o json | jq -e '.items | length == 0'
  kube get deployment -A -l "$operator_selector" -o json | jq -e '.items | length == 0'
  existing=$(kube get clusterrolebinding "$binding" --ignore-not-found -o name)
  [[ -z $existing ]]
  existing=$(kube get validatingadmissionpolicy "$policy" --ignore-not-found -o name)
  [[ -z $existing ]]
  existing=$(kube get validatingadmissionpolicybinding "$policy" --ignore-not-found -o name)
  [[ -z $existing ]]

  stage='operator installation race'
  for namespace in "$first" "$second"; do
    kube create namespace "$namespace"
    created_namespaces+=("$namespace")
  done
  helm install "$release" "$evidence/operator.tgz" --namespace "$first" --skip-crds \
    --set-string "image=$RHAF_OPERATOR_IMAGE" --wait --timeout 90s >"$evidence/install-a.log" 2>&1 &
  first_install=$!
  helm install "$release" "$evidence/operator.tgz" --namespace "$second" --skip-crds \
    --set-string "image=$RHAF_OPERATOR_IMAGE" --wait --timeout 90s >"$evidence/install-b.log" 2>&1 &
  second_install=$!
  first_result=0
  second_result=0
  wait "$first_install" || first_result=$?
  first_install=
  wait "$second_install" || second_result=$?
  second_install=
  cat "$evidence/install-a.log" "$evidence/install-b.log"
  if (( first_result == 0 && second_result != 0 )); then
    winner=$first
    loser=$second
  elif (( second_result == 0 && first_result != 0 )); then
    winner=$second
    loser=$first
  else
    printf 'Expected one successful Helm install. Got %s and %s.\n' "$first_result" "$second_result" >&2
    exit 1
  fi
  kube get deployment -A -l "$operator_selector" -o json | jq -e --arg winner "$winner" '
    (.items | length) == 1 and .items[0].metadata.namespace == $winner and
    .items[0].status.availableReplicas == 1
  '
  reservation=$(kube get clusterrolebinding "$binding" -o json | jq -e -cS '{uid: .metadata.uid, roleRef, subjects}')
  jq -e --arg role "$release.$winner" '.roleRef.name == $role' <<<"$reservation"
  # Test admission independently of the Helm install error.
  if kube -n "$loser" create deployment forbidden --image="$RHAF_OPERATOR_IMAGE" --dry-run=client -o json |
    jq --arg selectorKey 'app.kubernetes.io/name' '.metadata.labels[$selectorKey] = "rhaf-portal-operator"' |
    kube create --dry-run=server -f - >"$evidence/denial.log" 2>&1; then
    printf 'Singleton admission accepted a second operator Deployment\n' >&2
    exit 1
  fi
  cat "$evidence/denial.log"
  grep -F "$policy" "$evidence/denial.log"
  [[ $(kube get clusterrolebinding "$binding" -o json | jq -e -cS '{uid: .metadata.uid, roleRef, subjects}') == "$reservation" ]]

  create_core() {
    jq -n --arg name "$1" --arg image "$RHAF_CORE_IMAGE" --arg storage "$RHAF_STORAGE_CLASS" '{
      apiVersion: "rhaf.ai.redhat.com/v1alpha1", kind: "RHAFPortalCore",
      metadata: {name: $name},
      spec: {
        image: $image, storage: {storageClassName: $storage},
        management: {port: 8080, ingress: {enabled: false}},
        mcp: {port: 8081, ingress: {enabled: false}},
        wanakuConfig: {configMapRef: {name: "bootstrap", key: "wanaku.yaml"}}
      }
    }' | kube create -f -
    created_cores+=("$1")
  }

  condition() {
    local resource=$1 name=$2 type=$3 status=$4 reason=${5:-} current
    local deadline=$((SECONDS + 90))
    while (( SECONDS < deadline )); do
      current=$(kube -n "$winner" get "$resource" "$name" -o json) || return 1
      if jq -e --arg type "$type" --arg status "$status" --arg reason "$reason" '
        .metadata.generation as $generation |
        any(.status.conditions[]?; .type == $type and .status == $status and
          .observedGeneration == $generation and ($reason == "" or .reason == $reason))
      ' <<<"$current" >/dev/null; then
        jq -c --arg type "$type" '.status.conditions[] | select(.type == $type)' <<<"$current"
        return
      fi
      sleep 2
    done
    printf 'Timed out waiting for %s/%s condition %s=%s (%s)\n' "$resource" "$name" "$type" "$status" "$reason" >&2
    return 1
  }

  snapshot() {
    kube -n "$winner" get deployment/rhaf-core service/rhaf-core-management service/rhaf-core-mcp -o json |
      jq -e -cS '[.items[] | {uid: .metadata.uid, owners: .metadata.ownerReferences, kind, name: .metadata.name, spec}]'
  }

  stage='Core singleton reservation'
  kube -n "$winner" create configmap bootstrap --from-literal='wanaku.yaml={}'
  create_core "$first"
  condition "$core_kind" "$first" CoreAvailable True
  before_duplicate=$(snapshot)
  create_core "$second"
  condition "$core_kind" "$second" ConfigValid False DuplicateInstallation
  [[ $(snapshot) == "$before_duplicate" ]]

  stage='fixture readiness and registration'
  kube -n "$winner" create deployment fixture --image="$RHAF_FIXTURE_IMAGE" --port=8181 --dry-run=client -o json |
    jq '.spec.template.spec.containers[0] += {
      env: [{name: "QUARKUS_HTTP_HOST", value: "0.0.0.0"}, {name: "QUARKUS_HTTP_PORT", value: "8181"}],
      readinessProbe: {httpGet: {path: "/health", port: 8181}}
    }' | kube -n "$winner" create -f -
  kube -n "$winner" expose deployment fixture --port=8181
  oc -n "$winner" rollout status deployment/fixture --timeout=90s
  kube -n "$winner" exec deployment/fixture -- curl --version

  start_forward() {
    local management
    oc -n "$winner" port-forward --address=127.0.0.1 deployment/rhaf-core :8080 >"$evidence/core-forward.log" 2>&1 &
    forward_pid=$!
    local deadline=$((SECONDS + 25))
    while (( SECONDS < deadline )); do
      kill -0 "$forward_pid"
      management=$(awk '/127[.]0[.]0[.]1:.* -> 8080$/ {split($3, port, ":"); print port[2]; exit}' "$evidence/core-forward.log")
      if [[ -n $management ]]; then
        management_url=http://127.0.0.1:$management
        return
      fi
      sleep 1
    done
    cat "$evidence/core-forward.log" >&2
    return 1
  }

  probe() {
    kube -n "$winner" exec deployment/fixture -- curl --fail-with-body --silent --show-error --max-time 10 "$@"
  }

  mcp_post() {
    probe http://rhaf-core-mcp:8081/fixture-all/mcp \
      -H 'Content-Type: application/json' -H 'Accept: application/json, text/event-stream' \
      -H 'MCP-Protocol-Version: 2025-03-26' "$@"
  }

  tool_call() {
    mcp_post --data '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"rhaf-qualification","version":"1"}}}' |
      jq -e '.id == 1 and .result.protocolVersion == "2025-03-26"' || return 1
    local status
    status=$(mcp_post --output /dev/null --write-out '%{http_code}' \
      --data '{"jsonrpc":"2.0","method":"notifications/initialized"}') || return 1
    [[ $status == 202 ]] || return 1
    mcp_post --data '{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"read_state","arguments":{"target":"qualification"}}}' |
      jq -e '.id == 2 and (.error | not) and (.result | type == "object") and (.result.isError != true)'
  }

  registration() {
    probe http://rhaf-core-management:8080/api/rhaf/v1/forwards/fixture |
      jq -e -cS '.data | select(.state == "active" and (.registrationId | length > 0)) |
        {registrationId, state, name, address, namespaceBase, labels, credentialBindings}'
  }

  deadline=$((SECONDS + 25))
  until probe http://fixture:8181/health | jq -e '.status == "UP"'; do
    (( SECONDS < deadline ))
    sleep 1
  done
  start_forward
  fixture_url=http://fixture.$winner.svc:8181/mcp
  jq -n --arg address "$fixture_url" '{
    name: "fixture", address: $address, namespaceBase: "fixture", labels: {qualification: "manual"}
  }' | curl --fail-with-body --silent --show-error --max-time 15 "$management_url/api/rhaf/v1/forwards" \
    -H 'Content-Type: application/json' --data-binary @- |
    jq -e '.data.registrationId | length > 0'
  kill "$forward_pid"
  wait "$forward_pid" 2>/dev/null || true
  forward_pid=
  before_rollout=$(registration)
  tool_call

  stage='ordered Recreate rollout'
  failures=0
  pvc_before=$(kube -n "$winner" get pvc rhaf-core-data -o json |
    jq -e -c '. | select(.status.phase == "Bound") | {uid: .metadata.uid, volume: .spec.volumeName}')
  old_pod=$(kube -n "$winner" get pods -l "$core_selector" -o json |
    jq -e -r 'select(.items | length == 1) | .items[0].metadata.uid')
  kube -n "$winner" get deployment rhaf-core -o json | jq -e '.spec.strategy.type == "Recreate" and .spec.replicas == 1'
  oc -n "$winner" --request-timeout=105s get pods -l "$core_selector" --watch --output-watch-events -o json |
    jq --unbuffered -c '{type, uid: .object.metadata.uid, deleting: .object.metadata.deletionTimestamp,
      core: ([.object.status.containerStatuses[]? | select(.name == "core") | .state] | first // {})}' >"$evidence/pods.jsonl" &
  watch_pid=$!
  deadline=$((SECONDS + 15))
  until jq -e --arg old "$old_pod" 'select(.uid == $old and .core.running)' "$evidence/pods.jsonl" >/dev/null; do
    (( SECONDS < deadline ))
    sleep 1
  done
  old_generation=$(kube -n "$winner" get deployment rhaf-core -o jsonpath='{.metadata.generation}')
  kube -n "$winner" patch configmap bootstrap --type=merge \
    -p '{"data":{"wanaku.yaml":"# qualification rollout\n{}"}}'
  deadline=$((SECONDS + 40))
  until [[ $(kube -n "$winner" get deployment rhaf-core -o jsonpath='{.metadata.generation}') -gt $old_generation ]]; do
    (( SECONDS < deadline ))
    sleep 1
  done
  oc -n "$winner" rollout status deployment/rhaf-core --timeout=50s
  new_pod=$(kube -n "$winner" get pods -l "$core_selector" -o json |
    jq -e -r 'select(.items | length == 1) | .items[0].metadata.uid')
  [[ $new_pod != "$old_pod" ]]
  deadline=$((SECONDS + 10))
  until jq -e --arg new "$new_pod" 'select(.uid == $new and .core.running)' "$evidence/pods.jsonl" >/dev/null; do
    (( SECONDS < deadline ))
    sleep 1
  done
  cat "$evidence/pods.jsonl"
  if ! jq -es --arg old "$old_pod" --arg new "$new_pod" '
    to_entries as $events |
    ($events | map(select(.value.uid == $old and .value.core.terminated.finishedAt)) | first) as $oldEnd |
    ($events | map(select(.value.uid == $new and .value.core.running.startedAt)) | first) as $newStart |
    $oldEnd != null and $newStart != null and $oldEnd.key < $newStart.key and
    $oldEnd.value.core.terminated.finishedAt <= $newStart.value.core.running.startedAt and
    any(.[]; .uid == $old and .deleting) and all(.[]; .uid == $old or .uid == $new)
  ' "$evidence/pods.jsonl"; then
    printf 'FAIL: Pod watch did not establish Core exit before replacement startup\n' >&2
    failures=1
  fi
  pvc_after=$(kube -n "$winner" get pvc rhaf-core-data -o json |
    jq -e -c '. | select(.status.phase == "Bound") | {uid: .metadata.uid, volume: .spec.volumeName}')
  printf 'PVC before %s\nPVC after %s\n' "$pvc_before" "$pvc_after"
  [[ $pvc_after == "$pvc_before" ]]
  [[ $(registration) == "$before_rollout" ]]
  tool_call

  stage='invalid reference with listener port change'
  before_invalid=$(snapshot)
  for missing in map key; do
    map_name=bootstrap
    map_key=wanaku.yaml
    reason=ConfigMapNotFound
    if [[ $missing == map ]]; then
      map_name=nonexistent
    else
      map_key=nonexistent
      reason=ConfigMapKeyNotFound
    fi
    patch=$(jq -n --arg name "$map_name" --arg key "$map_key" '{
      spec: {management: {port: 9080}, wanakuConfig: {configMapRef: {name: $name, key: $key}}}
    }')
    kube patch "$core_kind" "$first" --type=merge -p "$patch"
    condition "$core_kind" "$first" ConfigValid False "$reason"
    if [[ $(snapshot) != "$before_invalid" ]]; then
      kube -n "$winner" get service rhaf-core-management rhaf-core-mcp -o json |
        jq -c '.items[] | {name: .metadata.name, ports: .spec.ports}'
      printf 'FAIL: invalid %s changed the existing deployment or services\n' "$missing" >&2
      failures=1
    fi
    if [[ $(registration) != "$before_rollout" ]]; then
      printf 'FAIL: invalid %s disrupted management traffic\n' "$missing" >&2
      failures=1
    fi
    if ! tool_call; then
      printf 'FAIL: invalid %s disrupted MCP traffic\n' "$missing" >&2
      failures=1
    fi
    kube patch "$core_kind" "$first" --type=merge \
      -p '{"spec":{"management":{"port":8080},"wanakuConfig":{"configMapRef":{"name":"bootstrap","key":"wanaku.yaml"}}}}'
    condition "$core_kind" "$first" ConfigValid True
    [[ $(snapshot) == "$before_invalid" ]]
  done

  stage='fixture registration ownership conflict'
  jq -n --arg address "$fixture_url" '{
    apiVersion: "rhaf.ai.redhat.com/v1alpha1", kind: "RHAFMCPServer",
    metadata: {name: "fixture"},
    spec: {address: $address, namespaceBase: "fixture", labels: {qualification: "declarative"}}
  }' | kube -n "$winner" create -f -
  if ! condition "$endpoint_kind" fixture Registered False RegistrationConflict ||
    [[ $(registration) != "$before_rollout" ]]; then
    printf 'FAIL: the operator did not reject the ownership conflict with the manual registration\n' >&2
    failures=1
  fi
  tool_call

  stage='lifecycle assertions'
  (( failures == 0 ))
)
```

**Expected result**

- Exactly one Helm release starts an operator. Admission denies another
  operator Deployment, and the reservation still names the winner.
- The second Core reports a duplicate installation. Its creation does not
  change the winner's Deployment or Services.
- The operator rejects a same-name declarative takeover of the manual
  registration. The registration and fixture call remain valid.
- The Pod watch captures the previous Core container's exit before the new
  container starts. The PVC UID, PV binding, registration, and fixture call
  survive the rollout.
- A missing ConfigMap and a missing key each produce a current-generation
  failure condition. The existing Deployment and Services remain unchanged.
  Management and MCP requests still succeed. The valid reference reconciles
  when restored.
- Cleanup exits successfully. If a case fails, retain the run ID, sanitized
  output, and cleanup result. A missing termination event is inconclusive
  evidence of rollout ordering. If cleanup reports a failure, resolve it
  before running another qualification.

## Remaining qualification cases

Use the candidate artifacts on OpenShift for the following cases before
recording full qualification.

| Case | Required evidence |
| --- | --- |
| Packaging and permissions | Portal assets, both listeners, and durable writes on the target storage class. Check the operator service account's namespace-scoped permissions, an unprivileged identity's port-forward denial, and the optional Lightspeed RBAC. See [operator packaging](https://github.com/rhaf-ai/rhaf-portal-operator/issues/8) and [Core packaging](https://github.com/rhaf-ai/rhaf-portal-core/issues/25). |
| Reservation and invalid startup | Keep the duplicate Core rejected when the winner is unavailable. Exercise an initial missing reference and separately test malformed bootstrap configuration. |
| Ownership | Repeat the conflict test with an old Core UID and a mismatched source UID. Compare the opaque registration ID, desired configuration, ownership metadata, and fixture behavior. |
| Secret rotation | Rotate a synthetic credential against a trusted HTTPS fixture. Observe ordered rollout, acceptance of the new credential, denial of the old one, and stable registration identity. Change unrelated keys and metadata and compare Pod UIDs. See [operator Secret rotation](https://github.com/rhaf-ai/rhaf-portal-operator/issues/7). |
| Endpoint deletion | Observe the finalizer before registration and while Core is unreachable. Require durable cleanup or a completion-confirmed RHAF 404 before finalizer removal. Cover pending 202, timeout, persistence failure, ownership conflict, and unrelated 404. Verify unrelated resources survive and Lightspeed cleanup does not hold the Core finalizer. See [endpoint deletion](https://github.com/rhaf-ai/rhaf-portal-operator/issues/10). |
| Core retention and recovery | Observe old runtime shutdown before reservation release. Compare the retained PVC binding, endpoint UIDs, administrator inputs, user metadata, and optional Lightspeed ledger. Require explicit metadata-only adoption, stable registration identity, and durable ownership across restart. Reject the wrong owner or source UID, a running old Core, and explicit registrations. See [operator retention](https://github.com/rhaf-ai/rhaf-portal-operator/issues/11) and [Core adoption](https://github.com/rhaf-ai/rhaf-portal-core/issues/27). |

Record missing candidate inputs and infrastructure failures separately from
product failures. Record the target OpenShift version, chart revision, image
digests, storage class, and recovery command with the run evidence. Keep
credential values out of evidence.
