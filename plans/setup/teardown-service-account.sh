#!/bin/bash
set -e

RHAF_PORTAL_SA_NAMESPACE="${RHAF_PORTAL_SA_NAMESPACE:-rhaf-portal-test-infra}"

echo "=== RHAF Portal Test Service Account Teardown ==="
echo "Service account namespace: ${RHAF_PORTAL_SA_NAMESPACE}"

oc delete clusterrolebinding rhaf-portal-test-runner --ignore-not-found=true
oc delete clusterrolebinding rhaf-portal-test-lightspeed-query --ignore-not-found=true
echo "PASS: clusterrolebinding deleted"

oc delete clusterrole rhaf-portal-test-runner --ignore-not-found=true
echo "PASS: clusterrole deleted"

oc delete serviceaccount rhaf-portal-test-runner -n "${RHAF_PORTAL_SA_NAMESPACE}" --ignore-not-found=true
echo "PASS: serviceaccount deleted"

echo ""
echo "Done. The namespace ${RHAF_PORTAL_SA_NAMESPACE} was not deleted."
