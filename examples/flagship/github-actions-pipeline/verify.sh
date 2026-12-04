#!/usr/bin/env bash
set -euo pipefail

container="${KEYCLOAK_CONTAINER:-github-actions-pipeline-keycloak-1}"
docker exec "$container" /opt/keycloak/bin/kcadm.sh config credentials \
  --server http://localhost:8080 --realm master --user admin --password admin >/dev/null

client="$(docker exec "$container" /opt/keycloak/bin/kcadm.sh get clients -r pipeline-example -q clientId=pipeline-web --fields clientId --format csv --noquotes)"
role="$(docker exec "$container" /opt/keycloak/bin/kcadm.sh get roles/pipeline-reader -r pipeline-example --fields name --format csv --noquotes)"
test "$client" = "pipeline-web"
test "$role" = "pipeline-reader"
printf 'verified client=%s role=%s\n' "$client" "$role"
