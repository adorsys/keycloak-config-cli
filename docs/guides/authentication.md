---
description: Authenticate keycloak-config-cli to the Admin REST API with least-privilege service credentials.
---

# Authenticate to Keycloak

keycloak-config-cli needs an access token that can perform every Admin REST
operation implied by the import. Choose one authentication method per run and
grant only the necessary administrative roles.

## Username and password

This is the simplest local-development setup and is the default grant type:

```bash
docker run --rm \
  -e KEYCLOAK_URL=http://keycloak:8080 \
  -e KEYCLOAK_USER=admin \
  -e KEYCLOAK_PASSWORD="$KEYCLOAK_ADMIN_PASSWORD" \
  -e IMPORT_FILES_LOCATIONS=/config/realm.yaml \
  -v "$PWD/keycloak":/config:ro \
  adorsys/keycloak-config-cli:latest
```

Avoid long-lived human credentials in automation. Keycloak documents the
[Direct Access Grants](https://www.keycloak.org/docs/latest/server_admin/#_oidc-auth-flows-direct),
and [OAuth 2.0 Security Best Current Practice](https://www.rfc-editor.org/rfc/rfc9700.html#section-2.4)
says the grant must not be used.

## Service account with client secret

Create a confidential client with service accounts enabled, map the required
realm-management roles to its service account, then use:

```bash
KEYCLOAK_CLIENTID=keycloak-config-cli
KEYCLOAK_CLIENTSECRET="$KEYCLOAK_CONFIG_CLI_SECRET"
KEYCLOAK_GRANTTYPE=client_credentials
```

Pass the original secret value. Do not percent-encode it; the CLI performs the
OAuth form encoding. Keycloak explains service-account setup in
[Using a service account](https://www.keycloak.org/docs/latest/server_admin/#_service_accounts).

On Keycloak 26.8.2 and later, the Admin REST API accepts tokens only from clients
that have the built-in `kc-admin-api` client scope. On upgrade Keycloak assigns it
to `admin-cli` and `security-admin-console` only, so add `kc-admin-api` as a
default client scope to any other client the CLI logs in with, including clients
that use a signed JWT. Without it, every Admin API call fails with
`HTTP 401 Unauthorized`. See "Admin REST API now enforces an audience check" in
Keycloak's [Upgrading Guide](https://www.keycloak.org/docs/latest/upgrading/index.html).

## Pre-acquired bearer token

Set `KEYCLOAK_AUTHORIZATION` to a raw token, without the `Bearer ` prefix. This
bypasses grant-based login. The CLI does not refresh it, so it must remain valid
for the complete run. This behavior is explicit in
[`hasAuthorization()`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/java/de/adorsys/keycloak/config/properties/KeycloakConfigProperties.java#L172-L181).

## Signed JWT client assertion

Set `KEYCLOAK_CLIENTASSERTIONFILE` and use `client_credentials`. The file
overrides `KEYCLOAK_CLIENTSECRET` and is read for every token request. A normal
signed-JWT setup must therefore refresh the file with a new assertion and unique
`jti`; do not mount one permanently reusable JWT.

For Kubernetes service-account federation, project a short-lived service-account
token and point the CLI at that file. Keycloak's exact server configuration is in
[Kubernetes service accounts](https://www.keycloak.org/docs/latest/server_admin/#_identity_broker_kubernetes).

## Non-master login realm

The global `/admin/serverinfo` endpoint normally requires permissions associated
with the master realm. For a non-master login realm, set:

```bash
KEYCLOAK_LOGINREALM=my-admin-realm
KEYCLOAK_SKIPSERVERINFO=true
KEYCLOAK_VERSION=26.8.1
```

Providing the server version preserves version-sensitive behavior while the
server-info call is skipped. The implementation and consequences are recorded in
the project's
[`SKIP_SERVER_INFO.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/docs/SKIP_SERVER_INFO.md#L1-L28).

## TLS and private certificate authorities

Prefer a truststore or the container's `/certificates/*.crt` mechanism over
`KEYCLOAK_SSLVERIFY=false`. Mutual TLS additionally requires a client keystore.
See the exact properties in [Configuration reference](../reference/configuration.md#tls-and-mutual-tls)
and Keycloak's [outgoing HTTPS truststore guide](https://www.keycloak.org/server/keycloak-truststore).

## Verify the result

Run the smallest representative import twice. The first run should apply the
change and the second should complete without unintended changes. If a request is
forbidden, add only the realm-management permission needed for that resource
type; do not solve a `403` by automatically granting every administrative role.
