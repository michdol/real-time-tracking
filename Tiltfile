load('ext://restart_process', 'docker_build_with_restart')
load('ext://dotenv', 'dotenv')

dotenv()
port = os.getenv('REGISTRY_PORT', '5000')

allow_k8s_contexts('k3d-dev')
default_registry('registry.localhost:5000')
k8s_yaml(kustomize('k8s/overlays/dev'))

TF_DIR = "infrastructure"

# 1. LocalStack & Terraform Infra
local_resource(
    'localstack-terraform',
    cmd='''
      if ! curl -sf http://localhost:4566/_localstack/health >/dev/null; then
        rm -f terraform.tfstate terraform.tfstate.backup &&
        nohup lstk start >/tmp/lstk.log 2>&1 &
        until curl -sf http://localhost:4566/_localstack/health >/dev/null; do sleep 1; done
      fi
      lstk terraform init -input=false &&
      lstk terraform apply -auto-approve -input=false
    ''',
    dir=TF_DIR,
    deps=[TF_DIR],
    ignore=[
        TF_DIR + '/.terraform/**',
        TF_DIR + '/.terraform.lock.hcl',
        TF_DIR + '/.terraform.tfstate.lock.info',
        TF_DIR + '/terraform.tfstate*',
        TF_DIR + '/localstack_providers_override.tf',
    ],
    labels=['infrastructure'],
)

# 2. Edge API
docker_build_with_restart(
    'rtt-edge',
    context='.',
    dockerfile='edge/Dockerfile',
    entrypoint=['fastapi', 'run', './src/edge/main.py', '--port', '8000', '--host', '0.0.0.0'],
    only=['./edge', './event_schemas/'],
    live_update=[
        fall_back_on(['edge/pyproject.toml', 'edge/uv.lock', 'protos']),
        sync('./edge/src', '/edge/src'),
    ]
)

# 3. Normalizer Worker (Scala — fast live_update via sbt stage)
local_resource(
    'normalizer-stage',
    cmd='setsid sbt --client stage',
    dir='normalizer',
    deps=[
        'normalizer/src/main',
        'normalizer/build.sbt',
        'normalizer/project/plugins.sbt',
        'normalizer/project/build.properties',
    ],
    labels=['workers'],
)

docker_build_with_restart(
    'rtt-normalizer',
    context='.',
    dockerfile='normalizer/Dockerfile',
    entrypoint=['/app/bin/normalizer'],
    only=[
        './normalizer/Dockerfile',
        './normalizer/target/universal/stage',
    ],
    live_update=[
        fall_back_on([
            'normalizer/build.sbt',
            'normalizer/project/plugins.sbt',
            'normalizer/project/build.properties',
            'normalizer/Dockerfile',
        ]),
        sync('./normalizer/target/universal/stage/lib', '/app/lib'),
    ],
)

k8s_resource('edge', port_forwards='8000:8000', labels=['services'])
k8s_resource(
    "normalizer",
    resource_deps=["normalizer-stage", "localstack-terraform"],
    labels=["workers"],
    port_forwards=["9464:9464"],
)
