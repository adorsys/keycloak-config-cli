#!/usr/bin/env bash
set -euo pipefail

example_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
project="kccli-benchmark"
results="${1:-$example_dir/results.csv}"
runs="${BENCHMARK_RUNS:-5}"

cleanup() {
  docker compose --project-name "$project" --file "$example_dir/docker-compose.yml" down --volumes
}
trap cleanup EXIT

docker compose --project-name "$project" --file "$example_dir/docker-compose.yml" up --detach --wait

printf 'phase,run,duration_ms,exit_code\n' > "$results"

run_import() {
  local phase="$1"
  local run="$2"
  local started finished exit_code
  started="$(date +%s%N)"
  set +e
  docker run --rm --network host \
    -e KEYCLOAK_URL=http://localhost:18380 \
    -e KEYCLOAK_USER=admin \
    -e KEYCLOAK_PASSWORD=admin \
    -e IMPORT_FILES_LOCATIONS=/config/realm.yaml \
    -e IMPORT_REMOTE_STATE_ENABLED=true \
    -e IMPORT_VALIDATE=true \
    -v "$example_dir:/config:ro" \
    adorsys/keycloak-config-cli:6.6.0-26.8.1
  exit_code="$?"
  set -e
  finished="$(date +%s%N)"
  printf '%s,%s,%s,%s\n' "$phase" "$run" "$(((finished - started) / 1000000))" "$exit_code" >> "$results"
  test "$exit_code" -eq 0
}

run_import create 1

for run in $(seq 1 "$runs"); do
  run_import repeat "$run"
done

container="${project}-keycloak-1"
docker exec "$container" /opt/keycloak/bin/kcadm.sh config credentials \
  --server http://localhost:8080 --realm master --user admin --password admin
docker exec "$container" /opt/keycloak/bin/kcadm.sh get realms/benchmark --fields realm,enabled

printf 'Results written to %s\n' "$results"
