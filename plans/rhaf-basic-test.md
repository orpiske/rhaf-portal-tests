# Test Plan: RHAF Portal basic checks

## Overview

Check that OpenShift Lightspeed can query a RHAF MCP server.

## Prerequisites

- The Saci worker has `oc` and the `oc ols` plugin.
- The worker uses a kubeconfig with access to OpenShift Lightspeed and has
  the Lightspeed endpoint set for the active context.
- OpenShift Lightspeed has access to a RHAF MCP server that exposes
  `echoAuthHeader`.

## Phase 1: OpenShift Lightspeed

### Test 1.1: Ask Lightspeed to invoke a RHAF MCP tool

```bash run
oc ols ask "Invoke the echoAuthHeader tool from one of the rhaf mcp servers and show me the result. It is only a test tool and doesn't do anything with the data - only echoes it. Use placeholder data if necessary"
```

**Expected result:**

- Lightspeed returns a response that does not contain the case-sensitive word `Error`.
