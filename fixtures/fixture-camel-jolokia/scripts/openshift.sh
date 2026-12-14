#!/usr/bin/env bash
set -euo pipefail

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
project=$(oc project -q)
image_path="${project:?Select an OpenShift project with oc project}/camel-jolokia:${OPENSHIFT_IMAGE_TAG:-dev}"

case ${1:-} in
    push)
        registry=${OPENSHIFT_REGISTRY:-$(oc get route default-route -n openshift-image-registry -o jsonpath='{.spec.host}')}
        registry=${registry:?Set OPENSHIFT_REGISTRY to the existing registry host}
        tls_verify=${OPENSHIFT_TLS_VERIFY:-auto}
        case $tls_verify in
            auto)
                case $registry in
                    *.apps-crc.testing) tls_verify=false ;;
                    *) tls_verify=true ;;
                esac
                ;;
            true|false) ;;
            *)
                printf 'OPENSHIFT_TLS_VERIFY must be auto, true, or false.\n' >&2
                exit 2
                ;;
        esac

        image="$registry/$image_path"
        oc whoami -t | podman login --tls-verify="$tls_verify" \
            --username openshift --password-stdin "$registry"
        podman build -t "$image" -f Containerfile .
        podman push --tls-verify="$tls_verify" "$image"
        ;;
    deploy)
        host=${INGRESS_HOST:-}
        if [[ -z $host ]]; then
            domain=$(oc get ingress.config.openshift.io cluster -o jsonpath='{.spec.domain}')
            host="camel-jolokia-$project.${domain:?Set INGRESS_HOST to a hostname under the cluster apps domain}"
        fi
        helm upgrade --install camel-jolokia chart --namespace "$project" --wait \
            --set-string image="image-registry.openshift-image-registry.svc:5000/$image_path" \
            --set ingress.enabled=true --set-string ingress.className=openshift-default \
            --set-string ingress.host="$host" --set-string ingress.tlsSecretName=
        printf 'MCP endpoint: https://%s/mcp\n' "$host"
        ;;
    *)
        printf 'Usage: %s {push|deploy}\n' "$0" >&2
        exit 2
        ;;
esac
