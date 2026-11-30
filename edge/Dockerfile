FROM python:3.13-slim AS build

COPY --from=ghcr.io/astral-sh/uv:0.13.9 /uv /uvx /bin/

WORKDIR /edge

COPY edge/pyproject.toml edge/uv.lock /edge/
COPY dcsa_codes /dcsa_codes
COPY event_schemas /event_schemas

RUN --mount=type=cache,target=/root/.cache/uv uv sync --frozen --no-dev --no-install-project

COPY edge/src /edge/src

RUN --mount=type=cache,target=/root/.cache/uv uv sync --frozen --no-dev

FROM python:3.13-slim

WORKDIR /edge

COPY --from=build /edge /edge
COPY --from=build /dcsa_codes /dcsa_codes
COPY --from=build /event_schemas /event_schemas

ENV PATH="/edge/.venv/bin:$PATH"

EXPOSE 8000

CMD ["fastapi", "dev", "./src/edge/main.py", "--port", "8000", "--host", "0.0.0.0"]

# ENTRYPOINT ["tail", "-f", "/dev/null"]
