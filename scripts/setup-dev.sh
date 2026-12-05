#!/usr/bin/env bash
set -euo pipefail

# Load .env from repo root if it exists
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="$SCRIPT_DIR/../.env"
if [ -f "$ENV_FILE" ]; then
    set -a
    source "$ENV_FILE"
    set +a
    echo "Loaded configuration from .env"
fi

# Configurable variables with defaults
REGISTRY_NAME="${REGISTRY_NAME:-registry}"
REGISTRY_PORT="${REGISTRY_PORT:-5000}"
KEDA_NAMESPACE="${KEDA_NAMESPACE:-keda}"
K3S_CONTEXT="${K3S_CONTEXT:-default}"
HOST_DOCKER_IP="${HOST_DOCKER_IP:-$(ip -4 addr show docker0 2>/dev/null | grep -oP '(?<=inet\s)\d+(\.\d+){3}' || echo "172.17.0.1")}"

export KUBECONFIG="${KUBECONFIG:-$HOME/.kube/config}"

echo "1. Checking local Docker registry ($REGISTRY_NAME on port $REGISTRY_PORT)..."
if ! docker ps -a --format '{{.Names}}' | grep -q "^${REGISTRY_NAME}$"; then
    docker run -d --restart=always -p "${REGISTRY_PORT}:5000" --name "$REGISTRY_NAME" registry:2
    echo "   -> Created local registry on localhost:${REGISTRY_PORT}."
else
    docker start "$REGISTRY_NAME" >/dev/null 2>&1 || true
    echo "   -> Local registry already running on localhost:${REGISTRY_PORT}."
fi

echo "2. Configuring k3s to trust localhost:${REGISTRY_PORT}..."
REG_FILE="/etc/rancher/k3s/registries.yaml"
if [ ! -f "$REG_FILE" ] || ! grep -q "localhost:${REGISTRY_PORT}" "$REG_FILE"; then
    sudo mkdir -p /etc/rancher/k3s
    cat <<EOF | sudo tee "$REG_FILE" >/dev/null
mirrors:
  "localhost:${REGISTRY_PORT}":
    endpoint:
      - "http://localhost:${REGISTRY_PORT}"
EOF
    echo "   -> Updated registries.yaml, restarting k3s..."
    sudo systemctl restart k3s
else
    echo "   -> k3s registry config already set."
fi

echo "3. Ensuring $KUBECONFIG permissions..."
mkdir -p "$(dirname "$KUBECONFIG")"
sudo cp /etc/rancher/k3s/k3s.yaml "$KUBECONFIG"
sudo chown "$USER:$USER" "$KUBECONFIG"
chmod 600 "$KUBECONFIG"

echo "4. Checking KEDA installation in namespace '$KEDA_NAMESPACE'..."
if ! kubectl get namespace "$KEDA_NAMESPACE" >/dev/null 2>&1; then
    helm repo add kedacore https://kedacore.github.io/charts >/dev/null
    helm repo update >/dev/null
    helm install keda kedacore/keda --namespace "$KEDA_NAMESPACE" --create-namespace
    echo "   -> Installed KEDA."
else
    echo "   -> KEDA already installed."
fi

echo ""
echo "✅ Dev environment ready!"
echo "   Registry:       localhost:${REGISTRY_PORT}"
echo "   Host Docker IP: ${HOST_DOCKER_IP} (verify this matches k8s/base/external-infra-bridge.yaml)"
echo "   Next step:      Run 'tilt up'"
