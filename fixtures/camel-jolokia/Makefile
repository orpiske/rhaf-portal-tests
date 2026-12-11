.DEFAULT_GOAL := image-local

export LOCAL_IMAGE ?= localhost/camel-jolokia:latest
export MINIKUBE_PROFILE ?= minikube
export INGRESS_HOST ?=
export OPENSHIFT_REGISTRY ?=
export OPENSHIFT_IMAGE_TAG ?= dev
export OPENSHIFT_TLS_VERIFY ?= auto

.PHONY: image-local image-minikube image-openshift deploy-minikube deploy-openshift dev-minikube dev-openshift-local

image-local:
	podman build -t "$$LOCAL_IMAGE" -f Containerfile .

image-minikube: image-local
	bash scripts/minikube.sh load

image-openshift:
	bash scripts/openshift.sh push

deploy-minikube:
	bash scripts/minikube.sh deploy

deploy-openshift:
	bash scripts/openshift.sh deploy

dev-minikube: image-minikube
	bash scripts/minikube.sh deploy

dev-openshift-local: image-openshift
	bash scripts/openshift.sh deploy
