# Procedure: OpenShift login

## Prerequisites

- The worker has `oc`.
- The worker environment provides `OPENSHIFT_API_URL` and the
  `OPENSHIFT_SA_TOKEN` secret.

## Phase 1: OpenShift login

### Step 1: Log in with the service account

```bash run
: "${OPENSHIFT_API_URL:?Set OPENSHIFT_API_URL}" "${OPENSHIFT_SA_TOKEN:?Set OPENSHIFT_SA_TOKEN}"
oc login "${OPENSHIFT_API_URL}" --token="${OPENSHIFT_SA_TOKEN}" --insecure-skip-tls-verify=true
```

**Expected result:**

- The login command exits with code 0.

### Step 2: Verify the active identity

```bash run
OC_USER=$(oc whoami) || return 1
EXPECTED_USER="system:serviceaccount:${RHAF_PORTAL_SA_NAMESPACE:-rhaf-portal-test-infra}:rhaf-portal-test-runner"
if [ "${OC_USER}" != "${EXPECTED_USER}" ]; then
  printf 'FAIL: expected %s, got %s\n' "${EXPECTED_USER}" "${OC_USER}"
  return 1
fi
printf 'PASS: logged in as %s\n' "${OC_USER}"
oc whoami --show-server && oc version
```

**Expected result:**

- The block exits with code 0 and reports the RHAF Portal test service account,
  the cluster API URL, and the OpenShift client and server versions.
