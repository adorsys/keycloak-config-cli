---
date: 2026-12-03
slug: keycloak-startup-import-vs-keycloak-config-cli
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - Compatibility
  - Configuration as Code
description: >-
  Compare Keycloak startup and offline realm imports with keycloak-config-cli
  before choosing an automation strategy for an existing realm.
---

# Keycloak startup import or keycloak-config-cli: choose the right tool

Keycloak's built-in import commands and keycloak-config-cli solve different
problems. The safest choice depends on whether Keycloak is running, whether the
realm already exists, and whether you need to reconcile later configuration
changes.

<!-- more -->

!!! info "Evidence reviewed on December 3, 2026"

    This article was checked against Keycloak's 26.8.2 import/export and Admin
    REST API documentation and the immutable keycloak-config-cli 6.6.0
    documentation. Those sources were reviewed separately; this article does
    not assert compatibility between Keycloak 26.8.2 and keycloak-config-cli
    6.6.0, and it makes no benchmark claim.

## The short answer

| Requirement | Prefer |
| --- | --- |
| Seed a realm only when Keycloak starts | Keycloak `--import-realm` |
| Replace a realm while Keycloak is stopped | Keycloak `kc.sh import` |
| Reconcile version-controlled YAML or JSON against a running server | keycloak-config-cli |
| Create a database-consistent backup | A database backup strategy, not either import path |

Keycloak documents that startup import reads JSON files from `data/import` and
skips a realm that already exists. That makes it appropriate for initial
seeding, not ongoing reconciliation. See the exact Keycloak section:
[Importing a realm during startup](https://www.keycloak.org/server/importExport#_importing_a_realm_during_startup).

keycloak-config-cli describes itself as declarative and idempotent, applies
configuration through the Admin API, accepts JSON or YAML based on Keycloak's
realm-export format, and does not require a Keycloak restart. See the pinned
[v6.6.0 README lines 26–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L26-L30).

## Option 1: Keycloak startup import

Start Keycloak with:

```bash
bin/kc.sh start --import-realm
```

For the Keycloak container, mount JSON files into
`/opt/keycloak/data/import`. Keycloak reads regular `.json` files from that
directory, ignores subdirectories, and skips a realm if it already exists.
Those behaviors are documented in
[Keycloak's startup-import section](https://www.keycloak.org/server/importExport#_importing_a_realm_during_startup).

Choose this path when the desired behavior is "create this realm on the first
startup." Do not expect a changed file to update an existing realm on a later
restart—the documented behavior is to skip it.

## Option 2: Keycloak offline import

Keycloak also provides an offline import command:

```bash
bin/kc.sh import --dir /path/to/export
```

The Keycloak server must not be running for this import path. Keycloak states
that `--override` defaults to `true`; it also warns that overwriting while
nodes are running can produce inconsistent caches. Read the exact sections for
[the import command and cluster warning](https://www.keycloak.org/server/importExport#_import_export_commands)
and [directory import behavior](https://www.keycloak.org/server/importExport#_importing_a_realm_from_a_directory).

Use offline import for controlled replacement or migration procedures where a
maintenance window is acceptable. Follow Keycloak's required JSON
[import-file naming conventions](https://www.keycloak.org/server/importExport#_import_file_naming_conventions).

## Option 3: Reconcile with keycloak-config-cli

For a running Keycloak server, a pinned keycloak-config-cli container can apply
a version-controlled realm configuration through the Admin API:

```bash
docker run --rm \
  -e KEYCLOAK_URL="https://keycloak.example.com" \
  -e KEYCLOAK_USER="${KEYCLOAK_USER}" \
  -e KEYCLOAK_PASSWORD="${KEYCLOAK_PASSWORD}" \
  -e IMPORT_FILES_LOCATIONS='/config/*' \
  -v "$PWD/realms:/config:ro" \
  adorsys/keycloak-config-cli:6.6.0-26.8.1
```

The command shape is taken from the pinned
[v6.6.0 Docker quick start](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L41-L53),
with the published kccli and Keycloak version pair pinned and the configuration
mounted read-only. Supply
credentials through your deployment platform's secret mechanism; do not put
real passwords in the article, repository, shell history, or image.

A minimal YAML file can start with:

```yaml
realm: example
enabled: true
clients:
  - clientId: example-web
    enabled: true
    publicClient: true
    redirectUris:
      - https://app.example.com/callback
```

The format is based on Keycloak's realm representation, but keycloak-config-cli
can manage resources across repeated runs rather than only seeding a missing
realm. Keycloak's REST reference confirms that the Admin API exposes realm
creation and update operations under
[Realms Admin](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_realms_admin).

## Verify before production

Use a disposable realm or non-production environment and verify all of these:

1. The command exits successfully.
2. `example-web` exists in the `example` realm.
3. Its redirect URI is exactly `https://app.example.com/callback`.
4. A second run produces no unintended configuration changes.
5. Removing an item from the file has the deletion behavior you expect.

The fifth check matters. With remote state enabled—the documented default in
v6.6.0—keycloak-config-cli limits purging to resources it previously created.
Disabling remote state changes that behavior. Review the exact
[v6.6.0 managed-resource lines 72–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L72-L74)
before changing this setting.

## What these tools do not replace

Do not treat a realm export as a complete backup. Keycloak explicitly says its
realm export has backup and restore limitations and does not include user and
admin events, persisted sessions, workflow state, or revoked tokens. See the
warning at the top of
[Keycloak's import/export guide](https://www.keycloak.org/server/importExport).

## Evidence

- [Keycloak 26.8.2 import/export guide](https://www.keycloak.org/server/importExport)
- [Exact Keycloak startup-import section](https://www.keycloak.org/server/importExport#_importing_a_realm_during_startup)
- [Exact Keycloak offline-import section](https://www.keycloak.org/server/importExport#_importing_a_realm_from_a_directory)
- [Keycloak Admin REST API: Realms Admin](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_realms_admin)
- [keycloak-config-cli v6.6.0 behavior, README lines 26–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L26-L30)
- [keycloak-config-cli v6.6.0 managed state, lines 72–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L72-L74)

## Related reading

- [Managed resources and deletion behavior](../../config/managed-resource.md)
- [Import file location patterns](../../config/import-settings.md)
- [keycloak-config-cli 6.5.0 release notes](2026-03-12-keycloak-config-cli-6-5-0-released.md)

[Review managed-resource behavior](../../config/managed-resource.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="import_strategy_managed_resources" }
[Open the pinned v6.6.0 documentation](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L26-L69){ .md-button data-analytics-event="source_open" data-analytics-label="import_strategy_v660_readme" }
