load('ext://restart_process', 'docker_build_with_restart')
load('ext://dotenv', 'dotenv')

dotenv()
port = os.getenv('REGISTRY_PORT', '5000')

allow_k8s_contexts('k3d-dev')
default_registry('registry.localhost:5000')
k8s_yaml(kustomize('k8s/overlays/dev'))

# 1. Edge API
docker_build_with_restart(
    'rtt-edge',
    context='.',
    dockerfile='edge/Dockerfile',
    entrypoint=['fastapi', 'run', './src/edge/main.py', '--port', '8000', '--host', '0.0.0.0'],
    only=['./edge', './event_schemas/', './dcsa_codes/'],
    live_update=[
        fall_back_on(['edge/pyproject.toml', 'edge/uv.lock', 'protos']),
        sync('./edge/src', '/edge/src'),
    ]
)

# 2. Normalizer Worker
docker_build_with_restart(
    'rtt-normalizer',
    context='.',
    dockerfile='normalizer/Dockerfile',
    entrypoint=['/normalizer/.venv/bin/python', '-u', 'src/normalizer/main.py'],
    only=['./normalizer', './event_schemas/', './dcsa_codes/'],
    live_update=[
        fall_back_on(['normalizer/pyproject.toml', 'normalizer/uv.lock', 'protos']),
        sync('./normalizer/src', '/normalizer/src'),
    ]
)

k8s_resource('edge', port_forwards='8000:8000', labels=['services'])
k8s_resource('normalizer', labels=['workers'])
