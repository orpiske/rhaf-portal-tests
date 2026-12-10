# RHAF Portal test service account

Use a dedicated OpenShift service account to run RHAF Portal test plans. The
`rhaf-portal-test-runner` account is in the shared `rhaf-portal-test-infra`
project. Test plans can use separate projects for each run.

## Create the service account

Log in to the test cluster as a cluster administrator. From the repository root,
run this command.

```bash
./plans/setup/create-service-account.sh
```

The script creates the project and service account, applies the ClusterRole,
creates the ClusterRoleBinding, and prints a token. Store the token as
`OPENSHIFT_SA_TOKEN` in your CI secret store or local test environment.
Keep the setup output private.

Use the token in a separate kubeconfig for test runs.

```bash
oc login "${OPENSHIFT_API_URL}" --token="${OPENSHIFT_SA_TOKEN}"
oc whoami
```

The expected identity is
`system:serviceaccount:rhaf-portal-test-infra:rhaf-portal-test-runner`.

The ClusterRole grants cluster-wide permissions for project management,
deployments, services, ingresses, pod logs and execution, and other resources
used to deploy test workloads. It also grants access to manage RBAC and
custom resource definitions for Helm deployments. Use this role on a test
cluster.

The role also grants read access to routes named `lightspeed-app-server`.
Run the setup script again to add this permission to an existing role.
If the Lightspeed operator is installed, the script also binds its
`lightspeed-operator-query-access` ClusterRole to the service account. Run the
script again if you install Lightspeed after you create the service account.

## Issue a new token

Run this command as a cluster administrator. The requested lifetime is 8760
hours. The API server determines the actual lifetime.

```bash
oc create token rhaf-portal-test-runner -n rhaf-portal-test-infra --duration=8760h
```

To request a different lifetime during setup, set `TOKEN_DURATION` before
running the creation script.

## Remove the service account

Use the cluster administrator kubeconfig to run this command.

```bash
./plans/setup/teardown-service-account.sh
```

The script removes the binding, role, and service account. It keeps the shared
project.

To use a different infrastructure project, set `RHAF_PORTAL_SA_NAMESPACE` before
both setup and teardown. Use the same project name in token commands and in
the expected identity.
