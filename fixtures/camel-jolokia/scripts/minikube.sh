#!/usr/bin/env bash
set -euo pipefail

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
profile=${MINIKUBE_PROFILE:-minikube}
image=${LOCAL_IMAGE:-localhost/camel-jolokia:latest}

case ${1:-} in
    load)
        podman save --format docker-archive "$image" | minikube -p "$profile" image load -
        ;;
    deploy)
        host=${INGRESS_HOST:-camel-jolokia.$(minikube -p "$profile" ip).nip.io}
        helm --kube-context "$profile" upgrade --install camel-jolokia chart --wait \
            --set-string image="$image" --set imagePullPolicy=Never \
            --set ingress.enabled=true --set-string ingress.host="$host" \
            --set-string ingress.tlsSecretName=
        printf 'MCP endpoint: https://%s/mcp\n' "$host"
        ;;
    *)
        printf 'Usage: %s {load|deploy}\n' "$0" >&2
        exit 2
        ;;
esac
