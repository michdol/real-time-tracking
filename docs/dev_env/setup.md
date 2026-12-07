# Local Development Setup Guide (`rtt` Monorepo)

**Stack:** WSL2 (Ubuntu) + Docker + `k3d` (k3s in Docker) + `Tilt` + External `Redpanda` & `LocalStack`

---

## Table of Contents
- [1. Prerequisites (One-Time Machine Setup)](#1-prerequisites-one-time-machine-setup)
- [2. Create the `k3d` Cluster & Local Registry](#2-create-the-k3d-cluster--local-registry)
- [3. Start External Infra (Redpanda + LocalStack)](#3-start-external-infra-redpanda--localstack)
- [4. Daily Dev Workflow (`tilt up`)](#4-daily-dev-workflow-tilt-up)
- [5. Common Gotchas & Quick Fixes](#5-common-gotchas--quick-fixes)

---

## 1. Prerequisites (One-Time Machine Setup)

Keep the repo inside the Linux filesystem (`~/repos/rtt`), **not** `/mnt/c/`, so file watching and Docker builds stay fast.

Install the required CLI tools inside WSL2:

```bash
# 1. kubectl
curl -LO "https://k8s.io(curl -L -s https://k8s.io)/bin/linux/amd64/kubectl"
sudo install -o root -g root -m 0755 kubectl /usr/local/bin/kubectl && rm -f kubectl

# 2. k3d (runs k3s inside Docker to avoid WSL2 kernel cgroup/proc bugs)
curl -s https://githubusercontent.com | bash

# 3. Helm (for KEDA)
curl -fsSL https://githubusercontent.com | bash

# 4. Tilt
curl -fsSL https://githubusercontent.com | bash
```

---

## 2. Create the `k3d` Cluster & Local Registry

1. **Create the cluster** with a built-in registry (`registry.localhost:5000`) and port `80` mapped to Traefik Ingress:
   ```bash
    k3d cluster create dev \
      --network redpanda-quickstart-multi-broker_redpanda_network \
      --registry-create registry.localhost:5000 \
      -p "80:80@loadbalancer"
   ```
2. **Install KEDA** (required so `k8s/overlays/prod` `ScaledObject` manifests work):
   ```bash
   helm install keda oci://ghcr.io/kedacore/charts/keda --namespace keda --create-namespace
   ```
3. **Verify cluster is ready:**
   ```bash
   kubectl get nodes
   # Expected: k3d-dev-server-0   Ready
   ```

---

## 3. Start External Infra (Redpanda + LocalStack)

Your Kubernetes pods connect to host Docker services via `k8s/base/external-infra-bridge.yaml` (`infra-external` -> `172.17.0.1`).

1. **Verify your Linux `docker0` IP** (usually `172.17.0.1`):
   ```bash
   ip -4 addr show docker0 | grep -oP '(?<=inet\s)\d+(\.\d+){3}'
   ```
2. **In your external Redpanda `docker-compose.yml`**, ensure the external listener advertises `172.17.0.1:19092` (not `localhost:19092`, which pods cannot reach):
   ```yaml
   --kafka-addr internal://0.0.0.0:9092,external://0.0.0.0:19092
   --advertise-kafka-addr internal://redpanda:9092,external://172.17.0.1:19092
   --schema-registry-addr internal://0.0.0.0:8081,external://0.0.0.0:18081
   ```
3. **Start Redpanda & LocalStack**, then verify k3d pods can reach Schema Registry:
   ```bash
   kubectl run curl-test --rm -i --restart=Never --image=curlimages/curl -- \
     curl -s http://infra-external:18081/subjects
   ```

---

## 4. Daily Dev Workflow (`tilt up`)

1. **Start everything** from `/home/kater/repos/rtt`:
   ```bash
   tilt up
   ```
2. **Open the Tilt Dashboard:** Press `Space` in the terminal (or open `http://localhost:10350` in Windows).
3. **Endpoints:**
   * **Edge API (via Tilt port-forward):** `http://localhost:8000` (`/health`, `/docs`)
   * **Edge API (via k3d Traefik Ingress):** `http://localhost`
4. **Hot-Reloading:**
   * Editing files in `edge/src/` or `normalizer/src/` syncs directly into the running pod and restarts the Python process in `<1s` without rebuilding the Docker image.
   * Editing `pyproject.toml`, `uv.lock`, `event_schemas/`, or `dcsa_codes/` triggers a full Docker image rebuild automatically.

---

## 5. Common Gotchas & Quick Fixes

* **Added or updated a local package (`event_schemas` / `dcsa_codes`)?**
  Because Dockerfiles run `uv sync --frozen`, you **must** update the lockfile in the service folder first or Docker will ignore the change:
  ```bash
  cd edge && uv lock && cd ..
  cd normalizer && uv lock && cd ..
  ```
* **Image Pull Error (`docker.io/library/rtt-...`):**
  Make sure `Tiltfile` has `default_registry('registry.localhost:5000')` and the image names in `Tiltfile` (`rtt-edge`, `rtt-normalizer`) match the `image:` fields in `k8s/base/*.yaml` with **no** `localhost:5000/` prefix.
* **Tilt `docker_build_with_restart` uses global Python instead of `.venv`:**
  Always specify the full venv binary path in `Tiltfile` entrypoints:
  `entrypoint=['/normalizer/.venv/bin/python', '-u', 'src/normalizer/main.py']`.
* **Resetting the cluster from scratch:**
  ```bash
  k3d cluster delete dev
  # Then re-run Step 2
  ```
