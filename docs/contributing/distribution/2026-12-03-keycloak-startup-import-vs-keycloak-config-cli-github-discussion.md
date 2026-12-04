# GitHub Discussion adaptation: Which realm import path should you use?

Publication state: published on December 3, 2026.

Published URL:
https://github.com/adorsys/keycloak-config-cli/discussions/1812

Category: General.

## Draft

Keycloak startup import and keycloak-config-cli are useful at different points
in a realm's lifecycle:

| Need | Recommended path |
| --- | --- |
| Seed a missing realm during startup | Keycloak `--import-realm` |
| Replace a realm while the server is stopped | Keycloak `kc.sh import` |
| Reconcile Git-managed YAML or JSON against a running server | keycloak-config-cli |

Why the distinction matters: Keycloak's official documentation says startup
import skips an existing realm. Its offline import path requires the server to
be stopped and includes a cluster-cache warning for overwrites. The exact
references are:

- [Startup import](https://www.keycloak.org/server/importExport#_importing_a_realm_during_startup)
- [Import command and warning](https://www.keycloak.org/server/importExport#_import_export_commands)
- [Directory import](https://www.keycloak.org/server/importExport#_importing_a_realm_from_a_directory)

keycloak-config-cli 6.6.0 documents a different model: declarative,
idempotent configuration through the Admin API without restarting Keycloak.
See the immutable
[v6.6.0 README lines 26–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L26-L30).

The full article includes a pinned Docker command, verification checklist, and
the remote-state deletion warning:
https://adorsys.github.io/keycloak-config-cli/blog/keycloak-startup-import-vs-keycloak-config-cli/

How are you handling realm configuration today: initial seeding, offline
replacement, or continuous reconciliation?

## LinkedIn

Keycloak startup import, offline import, and keycloak-config-cli are not three
names for the same workflow.

- `--import-realm` seeds a missing realm when Keycloak starts and skips an
  existing realm.
- `kc.sh import` is an offline replacement or migration path.
- keycloak-config-cli reconciles version-controlled YAML or JSON against a
  running server through the Admin API.

The comparison links directly to Keycloak's official import/export sections
and the immutable keycloak-config-cli 6.6.0 contract. It also explains why a
realm export is not a complete database backup and why deletion behavior must
be tested before production.

https://adorsys.github.io/keycloak-config-cli/blog/keycloak-startup-import-vs-keycloak-config-cli/

#Keycloak #GitOps #ConfigurationAsCode

## GitHub publication checklist

- [x] Website article is live.
- [x] Website link resolves successfully.
- [x] Discussion claims still match the canonical article.
- [x] Maintainer chooses the correct repository discussion category.
- [x] Publish only after explicit maintainer approval.
