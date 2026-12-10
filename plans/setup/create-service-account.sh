#!/bin/bash
set -e

RHAF_PORTAL_SA_NAMESPACE="${RHAF_PORTAL_SA_NAMESPACE:-rhaf-portal-test-infra}"
TOKEN_DURATION="${TOKEN_DURATION:-8760h}"

echo "=== RHAF Portal Test Service Account Setup ==="
echo "Service account namespace: ${RHAF_PORTAL_SA_NAMESPACE}"

# 1. Create the service account namespace if it doesn't exist
if oc get namespace "${RHAF_PORTAL_SA_NAMESPACE}" > /dev/null 2>&1; then
  echo "PASS: namespace ${RHAF_PORTAL_SA_NAMESPACE} already exists"
else
  oc new-project "${RHAF_PORTAL_SA_NAMESPACE}" --display-name="RHAF Portal Test Infrastructure" 2>/dev/null \
    || oc create namespace "${RHAF_PORTAL_SA_NAMESPACE}"
  echo "PASS: namespace ${RHAF_PORTAL_SA_NAMESPACE} created"
fi

# 2. Create the ServiceAccount
if oc get serviceaccount rhaf-portal-test-runner -n "${RHAF_PORTAL_SA_NAMESPACE}" > /dev/null 2>&1; then
  echo "PASS: serviceaccount rhaf-portal-test-runner already exists"
else
  oc create serviceaccount rhaf-portal-test-runner -n "${RHAF_PORTAL_SA_NAMESPACE}"
  echo "PASS: serviceaccount rhaf-portal-test-runner created"
fi

# 3. Create the ClusterRole for test infrastructure
cat <<EOF | oc apply -f -
apiVersion: rbac.authorization.k8s.io/v1
kind: ClusterRole
metadata:
  name: rhaf-portal-test-runner
  labels:
    app.kubernetes.io/part-of: rhaf-portal-test
rules:
  # Namespace/project management
  - apiGroups: ["", "project.openshift.io"]
    resources: ["namespaces", "projects", "projectrequests"]
    verbs: ["get", "list", "watch", "create", "delete"]

  # CRDs (Helm install/uninstall)
  - apiGroups: ["apiextensions.k8s.io"]
    resources: ["customresourcedefinitions"]
    verbs: ["get", "list", "watch", "create", "update", "patch", "delete"]

  # RBAC (Helm creates ClusterRoles/Bindings for the operator)
  - apiGroups: ["rbac.authorization.k8s.io"]
    resources: ["clusterroles", "clusterrolebindings", "roles", "rolebindings"]
    verbs: ["get", "list", "watch", "create", "update", "patch", "delete"]

  # Core resources
  - apiGroups: [""]
    resources: ["pods", "pods/log", "pods/exec", "services", "persistentvolumeclaims",
                 "configmaps", "secrets", "serviceaccounts", "events"]
    verbs: ["get", "list", "watch", "create", "update", "patch", "delete"]

  # Deployments and ReplicaSets
  - apiGroups: ["apps"]
    resources: ["deployments", "replicasets"]
    verbs: ["get", "list", "watch", "create", "update", "patch", "delete"]

  # Ingresses
  - apiGroups: ["networking.k8s.io"]
    resources: ["ingresses"]
    verbs: ["get", "list", "watch", "create", "update", "patch", "delete"]

  # Lightspeed route discovery
  - apiGroups: ["route.openshift.io"]
    resources: ["routes"]
    resourceNames: ["lightspeed-app-server"]
    verbs: ["get"]

  # Self subject access review (oc auth can-i)
  - apiGroups: ["authorization.k8s.io"]
    resources: ["selfsubjectaccessreviews"]
    verbs: ["create"]
EOF
echo "PASS: clusterrole rhaf-portal-test-runner applied"

# 4. Bind the ClusterRole to the ServiceAccount
if oc get clusterrolebinding rhaf-portal-test-runner > /dev/null 2>&1; then
  echo "PASS: clusterrolebinding rhaf-portal-test-runner already exists"
else
  oc create clusterrolebinding rhaf-portal-test-runner \
    --clusterrole=rhaf-portal-test-runner \
    --serviceaccount="${RHAF_PORTAL_SA_NAMESPACE}:rhaf-portal-test-runner"
  echo "PASS: clusterrolebinding rhaf-portal-test-runner created"
fi

# 5. Grant Lightspeed query access when the operator is installed
OLS_QUERY_ROLE=$(oc get clusterrole lightspeed-operator-query-access --ignore-not-found -o name)
if [ -n "$OLS_QUERY_ROLE" ]; then
  oc create clusterrolebinding rhaf-portal-test-lightspeed-query \
    --clusterrole=lightspeed-operator-query-access \
    --serviceaccount="${RHAF_PORTAL_SA_NAMESPACE}:rhaf-portal-test-runner" \
    --dry-run=client -o yaml | oc apply -f -
fi

# 6. Generate a token
echo ""
echo "=== Service Account Token ==="
TOKEN=$(oc create token rhaf-portal-test-runner -n "${RHAF_PORTAL_SA_NAMESPACE}" --duration="${TOKEN_DURATION}")
echo "${TOKEN}"
echo ""
echo "To log in as this service account:"
echo "  oc login <cluster-api-url> --token=<token-above>"
echo ""
echo "To verify:"
echo "  oc whoami"
echo "  # Expected: system:serviceaccount:${RHAF_PORTAL_SA_NAMESPACE}:rhaf-portal-test-runner"
