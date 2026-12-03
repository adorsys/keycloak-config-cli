---
date: 2027-02-18
slug: compatibility-testing-before-keycloak-upgrade
authors: [kccli-team]
categories: [Tutorials]
tags: [Compatibility, Configuration as Code, Keycloak 26]
description: >-
  Test keycloak-config-cli against an exact target Keycloak version before an
  upgrade using pinned images, staging imports, and application checks.
draft: true
---

# Test keycloak-config-cli compatibility before a Keycloak upgrade

“Supports Keycloak 26” is too broad for a production upgrade. Select an exact
server version, find the kccli build tested with it, and reproduce your realm
and application flows before changing production.

<!-- more -->

!!! info "What tested means"

    A version in the project matrix was exercised by automated verification.
    That does not certify every custom provider, extension, realm shape, or
    application flow.

## Start with immutable evidence

For keycloak-config-cli 6.6.0, the tagged CI matrix includes exact Keycloak
versions from 21.1.2 through 26.8.1 and selects compatibility profiles for
older server generations. Read the matrix and profile rules in
[v6.6.0 `ci.yaml` lines 34–113](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/.github/workflows/ci.yaml#L34-L113).

Use an immutable image containing both versions:

```text
adorsys/keycloak-config-cli:6.6.0-26.8.1
```

The exact image-tag forms are defined in
[v6.6.0 README lines 291–305](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L291-L305).
Do not use `latest`, `edge`, or a major-only alias for the upgrade rehearsal.

## Read both projects' migration evidence

Keycloak's official
[Upgrading Guide](https://www.keycloak.org/docs/latest/upgrading/index.html)
contains server migration instructions and version-specific changes. Review
every intermediate release relevant to the upgrade, plus the tagged
keycloak-config-cli changelog and release notes.

Absence from the kccli matrix is not proof of incompatibility, but it does mean
that combination lacks continuous project testing. Treat it as a combination
you must establish yourself rather than a supported fact.

## Rehearse against the exact target

1. Restore representative non-production data using your approved recovery
   procedure.
2. Start the exact target Keycloak image and required extensions.
3. Run the matching pinned keycloak-config-cli image with the production realm
   configuration and non-production secrets.
4. Verify resulting resources through the Admin API.
5. Run the import again and investigate unintended changes.
6. Exercise login, logout, token refresh, client credentials, required actions,
   identity brokering, user federation, and custom providers actually used by
   your environment.
7. Test rollback separately; do not assume a realm JSON export is a complete
   database rollback.

Keycloak explicitly documents that realm export omits persisted sessions,
workflow state, revoked tokens, and event data. See the backup warning in
[Importing and exporting realms](https://www.keycloak.org/server/importExport).

## Record a compatibility decision

Store evidence with the upgrade change:

| Evidence | Record |
| --- | --- |
| Server | Exact Keycloak image digest or immutable tag |
| Importer | Exact keycloak-config-cli image digest or immutable tag |
| Configuration | Commit SHA and resolved non-secret inputs |
| Extensions | Names and exact versions |
| Import | First and repeated-run results |
| Applications | Authentication flows and test results |
| Recovery | Backup and rollback rehearsal result |

Approve the upgrade based on this evidence, not only on a major-version label.

## Evidence

- [v6.6.0 exact Keycloak CI matrix and profiles](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/.github/workflows/ci.yaml#L34-L113)
- [v6.6.0 immutable Docker tag forms](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L291-L305)
- [Official Keycloak Upgrading Guide](https://www.keycloak.org/docs/latest/upgrading/index.html)
- [Official Keycloak export limitations](https://www.keycloak.org/server/importExport)

## Related reading

- [Tested Keycloak versions](../../compatibility/keycloak-versions.md)
- [Apply configuration from CI/CD](../../use-cases/ci-cd.md)
- [Troubleshooting](../../troubleshooting.md)

[Review the tested-version matrix](../../compatibility/keycloak-versions.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="upgrade_compatibility_matrix" }
[Open the official Keycloak upgrade guide](https://www.keycloak.org/docs/latest/upgrading/index.html){ .md-button data-analytics-event="source_open" data-analytics-label="upgrade_keycloak_guide" }
