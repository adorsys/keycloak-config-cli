# Medium adaptation: Keycloak startup import or keycloak-config-cli?

Publication state: published on December 3, 2026.

Published URL:
https://medium.com/@motouomvictor/keycloak-startup-import-or-keycloak-config-cli-54b269fd1948

Canonical URL to configure before publishing:
https://adorsys.github.io/keycloak-config-cli/blog/keycloak-startup-import-vs-keycloak-config-cli/

## Draft

Keycloak gives you more than one way to import a realm, and the options are not
interchangeable.

Use `--import-realm` when you want Keycloak to seed a missing realm during
startup. Keycloak reads JSON from `data/import`, and if that realm already
exists, it skips the import. The exact behavior is documented in
[Keycloak's startup-import guide](https://www.keycloak.org/server/importExport#_importing_a_realm_during_startup).

Use `kc.sh import` for an offline replacement or migration procedure. Keycloak
requires the server to be stopped for this path and warns about inconsistent
caches if an existing realm is overwritten while nodes are running. See
[Keycloak's import command warning](https://www.keycloak.org/server/importExport#_import_export_commands).

Use keycloak-config-cli when the requirement is to reconcile version-controlled
YAML or JSON against a running Keycloak server. The pinned v6.6.0 documentation
describes the tool as declarative and idempotent, using the Admin API without a
Keycloak restart:
[README lines 26–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L26-L30).

The operational distinction is simple:

- initial seed during startup: `--import-realm`;
- offline replacement: `kc.sh import`;
- ongoing desired-state reconciliation: keycloak-config-cli.

None of these should be presented as a complete backup strategy. Keycloak's
official guide documents the data omitted from realm exports:
[import/export limitations](https://www.keycloak.org/server/importExport).

Read the full comparison, command example, deletion warning, and verification
checklist on the canonical keycloak-config-cli website.

## Medium publication checklist

- [x] Website article is live.
- [x] Canonical URL is configured in Medium.
- [x] Links point to official Keycloak sections or immutable kccli sources.
- [x] No command or claim was added beyond the reviewed canonical article.
- [x] Final CTA links to the canonical website article.
