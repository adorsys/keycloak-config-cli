#!/usr/bin/env bash
set -euo pipefail

example_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
project="clickops-to-gitops"

docker compose --project-name "$project" --file "$example_dir/docker-compose.yml" up --detach --wait

docker run --rm --network host \
  -e KEYCLOAK_URL=http://localhost:18180 \
  -e KEYCLOAK_USER=admin \
  -e KEYCLOAK_PASSWORD=admin \
  -e IMPORT_FILES_LOCATIONS=/config/realm.yaml \
  -e IMPORT_REMOTE_STATE_ENABLED=true \
  -e IMPORT_VALIDATE=true \
  -v "$example_dir:/config:ro" \
  adorsys/keycloak-config-cli:6.6.0-26.8.1

KEYCLOAK_CONTAINER="${project}-keycloak-1" "$example_dir/verify.sh"

# A second run must preserve the declared state.
docker run --rm --network host \
  -e KEYCLOAK_URL=http://localhost:18180 \
  -e KEYCLOAK_USER=admin \
  -e KEYCLOAK_PASSWORD=admin \
  -e IMPORT_FILES_LOCATIONS=/config/realm.yaml \
  -e IMPORT_REMOTE_STATE_ENABLED=true \
  -e IMPORT_VALIDATE=true \
  -v "$example_dir:/config:ro" \
  adorsys/keycloak-config-cli:6.6.0-26.8.1

KEYCLOAK_CONTAINER="${project}-keycloak-1" "$example_dir/verify.sh"
