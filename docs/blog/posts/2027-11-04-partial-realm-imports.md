---
date: 2027-11-04
slug: partial-realm-imports
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Configuration as Code
  - GitOps
description: >-
  Split a Keycloak realm into focused kccli imports while preserving omission,
  empty-state, ordering, cache, and ownership semantics.
draft: true
---

# Use partial realm imports without creating partial ownership

Focused files can let different teams review clients, roles, or identity
providers independently. The danger is not file splitting itself; it is losing
track of which run owns a resource family and what omission or an empty array
means.

<!-- more -->

## There is no global partial mode in v6.6.0

keycloak-config-cli 6.6.0 exposes per-family `full` and `no-delete` modes plus
remote state. It does not expose a global `import.managed=partial` switch. The
exact supported settings are in
[`application.properties` lines 50–66](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L50-L66).

Partial import is a configuration design: include only the families a file
owns, preserve remote state, and set deletion behavior per family.

## Omit families you do not own

```yaml
realm: customer
roles:
  realm:
    - name: support-agent
```

This role-focused file omits clients and groups. Do not add `clients: []` or
`groups: []` as visual placeholders. The v6.6.0 contract says omission leaves a
family untouched, while an empty managed family expresses empty desired state.
Read the exact
[`MANAGED.md` lines 33–40](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L33-L40).

## Define dependency order

If a user references a role, the role must exist before the membership is
applied. If a mapper references a client scope or a flow references an identity
provider alias, those dependencies need an explicit order.

Use file naming or pipeline steps that encode the order, then test it from an
empty disposable realm. Do not assume a directory traversal order that the
project contract does not guarantee. The version-scoped import patterns are in
[`IMPORT.md` lines 7–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/IMPORT.md#L7-L30).

## Keep one ownership scope per resource

Two files or pipelines should not both declare the same client, role, group, or
flow unless their merge behavior is explicitly supported and tested. Use a
reviewable ownership table:

| Family | File or pipeline | Mode | Runtime writers |
| --- | --- | --- | --- |
| Realm roles | `10-roles.yaml` | `full` | none |
| Application clients | `20-clients.yaml` | `no-delete` | registration service |
| Users | not managed | n/a | federation and runtime |

Remote state is enabled by default in v6.6.0 and narrows cleanup to resources
tracked by kccli. It does not resolve conflicting writers automatically. See
[`MANAGED.md` lines 72–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L72-L74).

## Test deletion and cache separately

For every file:

1. import into an empty realm;
2. run the same file again;
3. add an out-of-band resource in the same family;
4. remove one kccli-owned resource from the file;
5. verify what remains under the selected mode; and
6. change only the cache key or cache setting in a separate test.

Do not use cache behavior as an ownership mechanism. A skipped unchanged file
does not prove the current realm state still matches the desired state.

## Evidence

- [v6.6.0 managed-family semantics](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L27-L74)
- [v6.6.0 import file contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/IMPORT.md#L7-L30)
- [Keycloak importing and exporting realms](https://www.keycloak.org/server/importExport)
- [Project partial-import guide](../../config/partial-imports.md)
- [Multi-file configuration article](2027-01-21-multi-file-realm-configuration-patterns.md)

## Related reading

- [Managed resources versus remote state](2027-03-04-managed-resources-vs-remote-state.md)
- [Managed-resource reference](../../config/managed-resource.md)
- [Import file guide](../../guides/import-files.md)

[Review partial-import guidance](../../config/partial-imports.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="partial_imports_guide" }
[Open the pinned managed contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L27-L74){ .md-button data-analytics-event="source_open" data-analytics-label="partial_imports_source" }
