---
title: Keycloak Upgrade Playbook
description: Evidence-based procedure for validating keycloak-config-cli configuration before, during, and after a Keycloak upgrade.
---

# Keycloak upgrade playbook

Treat a Keycloak upgrade and a kccli image change as two separately observable
changes. Test the exact pair you intend to deploy, preserve rollback evidence,
and verify behavior—not only a zero exit code.

## 1. Resolve the supported pair

Use the project's [Keycloak version matrix](../compatibility/keycloak-versions.md)
to select a published image tag. A tag proves that the project builds and tests
that pair; it does not prove your extensions, database, themes, providers, or
realm behavior.

Read every intervening official Keycloak
[Upgrading Guide](https://www.keycloak.org/docs/latest/upgrading/index.html) and
[release note](https://www.keycloak.org/docs/latest/release_notes/). Record
features removed, migrations required, defaults changed, and preview features
used by your realm.

## 2. Freeze the baseline

Record:

- current and target Keycloak versions and image digests;
- current and target kccli versions and image digests;
- database engine/version and extension inventory;
- kccli runtime properties and input checksums;
- custom providers, themes, scripts, and build-time options;
- critical login, token, broker, admin, and service-account journeys; and
- a tested database backup and restoration procedure.

Keycloak's realm export is not a database backup. Its official
[import/export guide](https://www.keycloak.org/server/importExport) states the
consistency requirements and data it omits.

## 3. Build a disposable rehearsal

Restore a sanitized production-like database or construct representative
realms. Match topology and database closely enough to expose migrations and
extension incompatibilities. Never point the rehearsal at production writers.

Run four isolated cases:

1. current Keycloak with current kccli;
2. target Keycloak with current kccli if that exact pair is supported;
3. current Keycloak with target kccli if supported; and
4. target Keycloak with target kccli.

This separates server behavior from importer behavior.

## 4. Exercise configuration behavior

For every supported pair:

- import the complete desired state;
- run the identical import again;
- apply one representative update;
- remove one disposable managed resource and verify deletion semantics;
- test an out-of-band resource under the selected managed mode;
- verify critical state independently through Admin REST or `kcadm.sh`; and
- run browser or protocol-level journeys for behavior that representations
  cannot prove.

Use the [managed-resource guide](../config/managed-resource.md) before any
deletion test.

## 5. Define rollout and rollback

Specify maintenance window, database backup, health checks, canary or staging
gate, config freeze, stop conditions, and the person authorized to roll back.
Rollback must account for database schema migration; an older server image may
not be safe against a database already migrated by a newer release.

Keycloak's supported health endpoints are documented in
[Enabling health checks](https://www.keycloak.org/observability/health).

## 6. Capture the decision

The approval record should contain exact versions/digests, test fixtures,
commands, results, unresolved warnings, rollback proof, reviewer, and date.
Attach it to the change request so a later investigation does not depend on
memory.

## After the upgrade

Re-run the same independent assertions, monitor login/token errors and latency,
then run kccli only in its approved ownership boundary. Update documentation
and fixtures when behavior changed. Keep the evidence for the next upgrade.

## Primary references

- [Keycloak Upgrading Guide](https://www.keycloak.org/docs/latest/upgrading/index.html)
- [Keycloak release notes](https://www.keycloak.org/docs/latest/release_notes/)
- [Keycloak import/export limitations](https://www.keycloak.org/server/importExport)
- [kccli v6.6.0 managed-resource contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L1-L74)
