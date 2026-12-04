---
date: 2027-03-04
slug: managed-resources-vs-remote-state
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Configuration as Code
  - GitOps
description: >-
  Separate per-resource deletion modes from remote-state ownership in
  keycloak-config-cli 6.6.0 before adopting an existing Keycloak realm.
draft: true
---

# Managed resources versus remote state: two different safety controls

`import.managed.<resource>` and `import.remote-state.enabled` are often treated
as two names for the same protection. They are not. One controls whether a
resource family may delete absent items; the other narrows which items are
considered owned by keycloak-config-cli.

<!-- more -->

!!! info "Version scope"

    This article describes the immutable keycloak-config-cli 6.6.0 contract.
    Check the defaults for the release you actually deploy.

## The two questions

For every configured resource family, ask:

1. **May this family delete absent resources?** That is the managed-resource
   mode: `full` or `no-delete`.
2. **Which existing resources are eligible for cleanup?** That is the
   remote-state boundary.

The exact project contract is in
[`MANAGED.md` lines 65–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L65-L74).
The executable defaults are in
[`application.properties` lines 40–66](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L40-L66).

## A decision table

| Remote state | Family mode | Practical boundary |
| --- | --- | --- |
| Enabled | `no-delete` | Configured items may be created or updated; absent items in that family are preserved. |
| Enabled | `full` | Cleanup is allowed, but limited to resources tracked as created by kccli. |
| Disabled | `no-delete` | The family still does not delete absent items, but other full-managed families lose the tracked-ownership boundary. |
| Disabled | `full` | Existing items missing from configuration may be purged even when kccli did not create them. |

This table summarizes the v6.6.0 documentation; it is not a substitute for a
non-production removal test for the exact resource family.

## When a family becomes managed

Omission and an empty list have different intent. For the documented group
example:

```yaml
realm: customer
# groups is omitted: leave the group family untouched
```

```yaml
realm: customer
groups: [] # manage the family and request no declared groups
```

The exact omission/empty-array behavior is documented in
[`MANAGED.md` lines 33–40](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L33-L40).
With `group=full`, the empty array is a deletion request within the active
remote-state boundary. With `group=no-delete`, it cannot delete absent groups.

## A conservative adoption configuration

For an existing realm that administrators still edit, start with remote state
and no-delete for shared families:

```properties
import.remote-state.enabled=true
import.managed.group=no-delete
import.managed.role=no-delete
import.managed.client=no-delete
import.managed.identity-provider=no-delete
```

There is no global v6.6.0 `import.managed=partial` property. The supported
settings are per family. Copy their exact names from the
[v6.6.0 defaults, lines 50–66](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L50-L66).

## Remote state is ownership metadata, not a backup

v6.6.0 stores remote state in realm attributes. The format and caveats are
described in
[`MANAGED.md` lines 6–25](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L6-L25).
Copying realms, changing cache keys, or using multiple writers can therefore
change what the CLI believes it owns.

Do not treat that metadata as rollback data. Keycloak's official
[import/export warning](https://www.keycloak.org/server/importExport) states
that realm exports omit operational data and are not a complete backup. Use a
tested database backup and restore procedure for destructive changes.

## Promotion procedure

Move one family from `no-delete` to `full` only after:

1. inventorying which system and people create that resource;
2. importing a uniquely named test item under the intended ownership settings;
3. repeating the same import;
4. removing only the test item from configuration;
5. verifying the exact deletion and all related resources; and
6. recording the version pair, settings, input, and Admin API result.

The project's managed-deletion fixture found an important transition detail:
switching an already-empty group configuration from `no-delete` to `full` did
not retroactively delete the preserved group in the tested 6.6.0/26.8.1 pair.
Read the [validation record](../../contributing/validation/2026-12-03-managed-resource-deletion.md)
before assuming a mode change retroactively changes ownership.

## Evidence

- [v6.6.0 managed-resource contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L27-L74)
- [v6.6.0 executable defaults](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L40-L66)
- [Keycloak import/export limitations](https://www.keycloak.org/server/importExport)
- [Executed managed-deletion validation](../../contributing/validation/2026-12-03-managed-resource-deletion.md)

## Related reading

- [Managed-resource reference](../../config/managed-resource.md)
- [Safe managed-resource deletion](2026-12-17-safe-managed-resource-deletion.md)
- [From ClickOps to GitOps](2026-12-04-from-clickops-to-gitops.md)

[Review the exact defaults](../../config/managed-resource.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="managed_vs_state_defaults" }
[Open the v6.6.0 contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L27-L74){ .md-button data-analytics-event="source_open" data-analytics-label="managed_vs_state_source" }
