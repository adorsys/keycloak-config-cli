---
date: 2026-12-04
slug: migrating-realms-with-normalization
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Configuration as Code
  - Migration
  - Normalization
description: >-
  Turn a noisy Keycloak realm export into reviewable YAML with
  keycloak-config-cli normalization, then remove environment-specific residue.
---

# Migrate a Keycloak realm with normalization—and human review

Realm exports contain valuable configuration, but they also contain generated
identifiers, explicit defaults, empty collections, and environment-specific
values. keycloak-config-cli's `NORMALIZE` operation reduces that noise. It does
not decide what your intended production configuration should be.

<!-- more -->

!!! warning "A limitation observed in v6.6.0"

    In the tested fixture, normalization removed a generated client `id` but
    retained the top-level realm `id`. The reviewed output removes that realm
    ID manually. Do not assume every generated identifier disappears.

![Realm export normalization followed by human review](../../static/images/blog/realm-normalization-flow.svg)

## Export with the right expectation

Keycloak documents several export paths with different behavior. The Admin
Console performs a partial export, masks secrets, and warns that its output is
not suitable for backup or server-to-server data transfer. The exact section
is [Importing and exporting by using the Admin Console](https://www.keycloak.org/server/importExport#_importing_and_exporting_by_using_the_admin_console).

Offline `kc.sh export` has its own consistency and operational requirements.
Read [Import / Export Commands](https://www.keycloak.org/server/importExport#_import_export_commands)
before selecting a source. No realm export is a complete database backup.

## Run the version-scoped transform

The reproducible fixture runs:

```bash
docker run --rm \
  -v "$PWD/examples/flagship/realm-normalization:/work" \
  adorsys/keycloak-config-cli:6.6.0-26.8.1 \
  --run.operation=NORMALIZE \
  --normalization.files.input-locations=/work/before-realm.json \
  --normalization.files.output-directory=/work/output \
  --normalization.output-format=YAML \
  --normalization.fallback-version=26.8.1
```

The operation and its required locations are documented in the immutable
[v6.6.0 normalization guide, lines 1–51](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/NORMALIZE.md#L1-L51).
The fallback version is explicit because normalization rules can depend on the
Keycloak model version.

Run the local comparison with:

```bash
./examples/flagship/realm-normalization/run-normalization.sh
```

## Compare all three states

The input contains an illustrative realm ID, client ID, and explicit defaults:

```json
{
  "id": "generated-id-do-not-keep",
  "realm": "normalization-example",
  "registrationAllowed": false,
  "clients": [{
    "id": "generated-client-id",
    "clientId": "normalized-web",
    "enabled": true,
    "publicClient": true
  }]
}
```

The actual normalized v6.6.0 output removed the client ID and many default
values, but retained the realm ID and several empty collections:

```yaml
---
id: "generated-id-do-not-keep"
realm: "normalization-example"
displayName: "Normalization Example"
enabled: true
requiredCredentials: []
clients:
  - clientId: "normalized-web"
    publicClient: true
    redirectUris:
      - "https://normalized.example.com/callback"
```

After human review, the intended configuration is smaller:

```yaml
realm: normalization-example
displayName: Normalization Example
enabled: true
clients:
  - clientId: normalized-web
    publicClient: true
    redirectUris:
      - https://normalized.example.com/callback
```

All three complete files are under
[`examples/flagship/realm-normalization`](https://github.com/adorsys/keycloak-config-cli/tree/codex/complete-editorial-roadmap/examples/flagship/realm-normalization).

## Review what automation cannot infer

Before committing normalized output, inspect:

- realm and resource IDs tied to the source environment;
- secrets, credentials, keys, certificates, and SMTP passwords;
- redirect URIs, web origins, URLs, hostnames, and identity-provider endpoints;
- LDAP or user-storage connection settings;
- generated defaults that you do not intend to own;
- users, sessions, events, and other data that should not be configuration;
- deletion behavior when a field is omitted or represented as an empty array.

Keycloak explicitly warns that environment variables can substitute any realm
configuration field and that sensitive values require care. See
[Using environment variables within realm configuration files](https://www.keycloak.org/server/importExport#_using_environment_variables_within_the_realm_configuration_files).

## Test the reviewed file as a migration

Normalization only transforms a document. It does not prove that the reviewed
file imports cleanly or preserves application behavior.

1. Start a disposable Keycloak version matching the migration target.
2. Apply the reviewed YAML with a matching keycloak-config-cli image.
3. Verify clients, roles, groups, flows, identity providers, and user profile.
4. Exercise login, logout, token refresh, and service-account paths in scope.
5. Run the import a second time and verify the same state.
6. Record every field intentionally removed after normalization.

The companion matrix executed this fixture with every keycloak-config-cli
6.6.0 image in the project's current Keycloak CI matrix, from 21.1.2 through
26.8.1. That test uncovered a separate limitation: the release does not embed
an exact normalization baseline for every compatible server image. Versions
22.0.4, 23.0.7, 24.0.5, 25.0.1, and 26.6.2 used an explicit nearby baseline
and emitted a model-version mismatch warning. The exact mapping and results are
in the [validation record](../../contributing/validation/2026-12-04-flagship-series.md).

Passing the deliberately small fixture does not prove that fields introduced
between mismatched model versions normalize identically. Prefer an exact
embedded baseline. When none exists, preserve the warning, compare every
changed field, and import-test the result against the real target version. The
project's broader compatibility policy is explained in
[Compatibility](../../compatibility/overview.md).

## Evidence

- [Executable flagship validation](../../contributing/validation/2026-12-04-flagship-series.md)
- [Keycloak import/export guide](https://www.keycloak.org/server/importExport)
- [Keycloak Admin Console export limitations](https://www.keycloak.org/server/importExport#_importing_and_exporting_by_using_the_admin_console)
- [keycloak-config-cli v6.6.0 normalization guide](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/NORMALIZE.md#L1-L51)

## Related reading

- [Normalize an export](../../guides/normalize-export.md)
- [Migrate an existing realm](../../use-cases/migrate-existing-realm.md)
- [Compatibility policy](../../compatibility/overview.md)

[Run the normalization fixture](https://github.com/adorsys/keycloak-config-cli/tree/codex/complete-editorial-roadmap/examples/flagship/realm-normalization){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="normalization_example" }
[Open the migration guide](../../use-cases/migrate-existing-realm.md){ .md-button data-analytics-event="article_cta" data-analytics-label="normalization_migration" }
