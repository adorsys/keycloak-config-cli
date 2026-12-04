---
date: 2027-11-18
slug: minimal-keycloak-configurations
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Configuration as Code
  - GitOps
description: >-
  Reduce a Keycloak realm export to intentional kccli YAML without assuming
  normalization removes every ID, secret, default, or environment value.
draft: true
---

# Build minimal Keycloak configurations from intent, not deletion lists

A minimal configuration contains the fields your team intentionally owns. It
is not “an export after deleting a long universal list.” Keycloak defaults and
representations change by version, and a field that is default in one realm may
be a deliberate security setting in another.

<!-- more -->

## Start with normalization, then review

```bash
docker run --rm \
  -v "$PWD/export:/work/input:ro" \
  -v "$PWD/normalized:/work/output" \
  adorsys/keycloak-config-cli:6.6.0-26.8.1 \
  --run.operation=NORMALIZE \
  --normalization.files.input-locations=/work/input/realm.json \
  --normalization.files.output-directory=/work/output \
  --normalization.output-format=YAML \
  --normalization.fallback-version=26.8.1
```

The immutable operation contract is in
[`NORMALIZE.md` lines 1–51](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/NORMALIZE.md#L1-L51).
Use a baseline matching the export's Keycloak model when one exists.

## Do not assume all generated values disappear

The project's executed 6.6.0 fixture removed a generated client ID but retained
the top-level realm ID. It also preserved some empty collections. See the
[flagship validation record](../../contributing/validation/2026-12-04-flagship-series.md)
and the full
[normalization article](2026-12-04-migrating-realms-with-normalization.md).

This observed limitation is why a generic `jq` command that deletes every
field named `id` is not the canonical method. Some identifiers or references
may be required, while other environment-specific fields do not use the name
`id` at all.

## Review by category

### Identity and references

Remove generated realm or resource IDs only after confirming the importer uses
stable names or aliases for that relationship.

### Secrets and key material

Replace client secrets, identity-provider secrets, SMTP passwords, LDAP
credentials, private keys, and certificates with runtime substitution. Keycloak
warns that realm files can reference arbitrary environment variables; read
[Using environment variables within realm configuration files](https://www.keycloak.org/server/importExport#_using_environment_variables_within_the_realm_configuration_files).

### Environment-specific endpoints

Review redirect URIs, web origins, frontend URLs, issuer and provider endpoints,
LDAP hosts, SMTP hosts, and application links.

### Defaults and empty collections

Keep a non-default value when it expresses security or application intent.
Remove a default only when you are willing to inherit the target version's
default after an upgrade. Treat an empty resource family as a possible deletion
request, not harmless noise.

### Operational data

Do not make sessions, events, revoked tokens, or a production user population
part of a configuration-as-code claim. Keycloak's official
[import/export warning](https://www.keycloak.org/server/importExport) explains
the format's backup limitations.

## Prove the minimal file is sufficient

1. Apply it to an empty disposable realm matching the target version.
2. Verify every declared resource through the Admin API.
3. Exercise login, logout, token, service-account, and broker paths in scope.
4. Import the same file again.
5. Compare the resulting realm state with an approved expectation.
6. Upgrade the disposable server and rerun the behavior tests.

Minimality is valuable only when the omitted fields remain intentionally owned
by Keycloak defaults or another system.

## Evidence

- [v6.6.0 normalization contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/NORMALIZE.md#L1-L51)
- [Executed normalization evidence](../../contributing/validation/2026-12-04-flagship-series.md)
- [Keycloak import/export guide](https://www.keycloak.org/server/importExport)
- [Project normalize-export guide](../../guides/normalize-export.md)

## Related reading

- [Migrate realms with normalization](2026-12-04-migrating-realms-with-normalization.md)
- [Migrate an existing realm](../../use-cases/migrate-existing-realm.md)
- [Partial realm imports](2027-11-04-partial-realm-imports.md)

[Open the normalization guide](../../guides/normalize-export.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="minimal_config_guide" }
[Run the verified fixture](https://github.com/adorsys/keycloak-config-cli/tree/feat/documentation/examples/flagship/realm-normalization){ .md-button data-analytics-event="article_cta" data-analytics-label="minimal_config_fixture" }
