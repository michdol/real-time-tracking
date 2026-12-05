FROM python:3.13-slim AS build

COPY --from=ghcr.io/astral-sh/uv:0.13.9 /uv /uvx /bin/

WORKDIR /normalizer

COPY normalizer/pyproject.toml normalizer/uv.lock /normalizer/
COPY dcsa_codes /dcsa_codes
COPY event_schemas /event_schemas

RUN --mount=type=cache,target=/root/.cache/uv uv sync --frozen --no-dev --no-install-project

COPY normalizer/src /normalizer/src

RUN --mount=type=cache,target=/root/.cache/uv uv sync --frozen --no-dev

FROM python:3.13-slim

WORKDIR /normalizer

COPY --from=build /normalizer /normalizer
COPY --from=build /dcsa_codes /dcsa_codes
COPY --from=build /event_schemas /event_schemas

ENV PATH="/normalizer/.venv/bin:$PATH"

CMD ["python", "-u", "src/normalizer/main.py"]

# ENTRYPOINT ["tail", "-f", "/dev/null"]
