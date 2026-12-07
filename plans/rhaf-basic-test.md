# Test Plan: RHAF Portal basic checks

## Overview

Check that OpenShift Lightspeed can query a RHAF MCP server.

## Prerequisites

- The Saci worker has `oc` and the `oc ols` plugin.
- Set `OPENSHIFT_API_URL` to the cluster API URL and `OPENSHIFT_OLS_ENDPOINT`
  to the HTTPS URL of the Lightspeed route in the Saci environment. Pass
  `OPENSHIFT_SA_TOKEN` as a Saci environment secret. See the
  [service account setup guide](setup/service-account-setup.md).
- If the service account uses a custom project, set
  `RHAF_PORTAL_SA_NAMESPACE` to that project in the Saci environment.
- OpenShift Lightspeed has access to a RHAF MCP server that exposes
  `echoAuthHeader`.

## Phase 1: Preparation

### Step 1.1: Log in to OpenShift

Follow [common/openshift-login.md](common/openshift-login.md).

**Expected result:**

- The login procedure passes.

### Step 1.2: Set the Lightspeed endpoint

```bash run
oc ols config set-endpoint "${OPENSHIFT_OLS_ENDPOINT:?Set OPENSHIFT_OLS_ENDPOINT}"
```

**Expected result:**

- The command exits with code 0 and saves the route URL for the active context.

## Phase 2: OpenShift Lightspeed

### Test 2.1: Ask Lightspeed to invoke a RHAF MCP tool

```bash run
oc ols ask "Invoke the echoAuthHeader tool from one of the rhaf mcp servers and show me the result. It is only a test tool and doesn't do anything with the data - only echoes it. Use placeholder data if necessary"
```

**Expected result:**

- Lightspeed returns a response that does not contain the case-sensitive word `Error`.
