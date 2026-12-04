#!/usr/bin/env bash
set -euo pipefail

container="${KEYCLOAK_CONTAINER:-clickops-to-gitops-keycloak-1}"

docker exec "$container" /opt/keycloak/bin/kcadm.sh config credentials \
  --server http://localhost:8080 --realm master --user admin --password admin >/dev/null

realm_enabled="$(docker exec "$container" /opt/keycloak/bin/kcadm.sh get realms/customer-portal --fields enabled --format csv --noquotes)"
client_count="$(docker exec "$container" /opt/keycloak/bin/kcadm.sh get clients -r customer-portal -q clientId=customer-web --fields clientId --format csv --noquotes | wc -l)"
role_count="$(docker exec "$container" /opt/keycloak/bin/kcadm.sh get roles/customer-support -r customer-portal --fields name --format csv --noquotes | wc -l)"
group_count="$(docker exec "$container" /opt/keycloak/bin/kcadm.sh get groups -r customer-portal -q search=customers --fields name --format csv --noquotes | wc -l)"

test "$realm_enabled" = "true"
test "$client_count" -eq 1
test "$role_count" -eq 1
test "$group_count" -eq 1

printf 'verified realm=customer-portal client=customer-web role=customer-support group=customers\n'
