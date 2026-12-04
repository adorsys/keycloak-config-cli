#!/usr/bin/env bash
set -euo pipefail

example_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
project="github-actions-pipeline"
docker compose --project-name "$project" --file "$example_dir/docker-compose.yml" up --detach --wait

run_import() {
  local file="$1"
  docker run --rm --network host \
    -e KEYCLOAK_URL=http://localhost:18181 \
    -e KEYCLOAK_USER=admin \
    -e KEYCLOAK_PASSWORD=admin \
    -e IMPORT_FILES_LOCATIONS="/config/$file" \
    -e IMPORT_VALIDATE=true \
    -v "$example_dir/keycloak:/config:ro" \
    adorsys/keycloak-config-cli:6.6.0-26.8.1
}

run_import realm.yaml
KEYCLOAK_CONTAINER="${project}-keycloak-1" "$example_dir/verify.sh"
run_import realm.yaml
KEYCLOAK_CONTAINER="${project}-keycloak-1" "$example_dir/verify.sh"

if run_import invalid-realm.yaml; then
  printf 'expected invalid configuration to fail\n' >&2
  exit 1
fi

printf 'verified success, repeated import, and failure behavior\n'
