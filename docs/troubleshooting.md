---
title: Troubleshooting keycloak-config-cli
description: Diagnose missing import files, authentication and authorization failures, TLS errors, version mismatches, deletion surprises, and slow imports.
---

# Troubleshooting

## The CLI finds no files

- Print or inspect the mounted directory in the same container/job.
- Confirm `IMPORT_FILES_LOCATIONS`, not `IMPORT_FILES`.
- Quote shell glob patterns so the CLI, not the host shell, resolves them.
- Hidden files are excluded unless `IMPORT_FILES_INCLUDE_HIDDEN_FILES=true`.
- Check exclusion patterns.

See the canonical pattern examples in
[`docs/IMPORT.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/docs/IMPORT.md#L7-L30).

## `401 Unauthorized`

Confirm the login realm, client ID, grant type, and secret/password. A client
secret containing `+`, `%`, or other reserved characters must be supplied in its
original form; do not pre-encode it. For a bearer token, omit the `Bearer `
prefix and ensure it remains valid for the whole run.

## `403 Forbidden`

Authentication succeeded but the token cannot perform an Admin REST operation.
Map the necessary realm-management roles to the service account or user. With a
non-master login realm, also set `KEYCLOAK_SKIPSERVERINFO=true` and provide the
server version. Keycloak's service-account role mapping is documented in
[Using a service account](https://www.keycloak.org/docs/latest/server_admin/#_service_accounts).

## TLS handshake or certificate failure

Do not make `KEYCLOAK_SSLVERIFY=false` the permanent fix. Add the private CA to a
truststore, or mount `.crt` files under `/certificates` in the Docker image and
set `USE_SYSTEM_CA_CERTS=1`. For mutual TLS, configure the client keystore too.

## A resource is deleted unexpectedly

Stop further production runs. Check:

1. `import.remote-state.enabled`;
2. the relevant `import.managed.<resource>` mode;
3. whether the resource family appears as an empty array;
4. whether two pipelines share ownership or a cache key;
5. whether state attributes were copied, removed, or encrypted with a different key.

Read [Managed resources](config/managed-resource.md) before retrying.

## An unchanged file is skipped

The checksum cache is enabled by default. Change the input or intentionally use a
different `IMPORT_CACHE_KEY` for a different ownership scope. To force diagnosis,
temporarily disable the cache in a non-production run; do not change cache
settings blindly in production.

## Variable substitution fails

- Enable `IMPORT_VARSUBSTITUTION_ENABLED=true`.
- Use `$(env:NAME)` for environment variables.
- For JSON arrays, supply valid JSON and leave the expression unquoted.
- Mount files in the CLI container, not only in the Keycloak container.
- Keep `undefined-is-error=true` so missing production inputs fail loudly.
- JavaScript syntax additionally requires script evaluation to be enabled.

## Normalization omits configuration

Users are not normalized and components are not fully handled. Compare the
output with the original export and read the version-matched
[`NORMALIZE.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/docs/NORMALIZE.md#L46-L51).

## Collecting a useful issue report

Include the CLI version, Keycloak version, deployment method, smallest redacted
configuration, exact command or environment-variable names, exception, and
whether a second run behaves differently. Never attach passwords, tokens, client
secrets, private keys, or an unreviewed realm export. Search or open an issue at
[GitHub Issues](https://github.com/adorsys/keycloak-config-cli/issues).
