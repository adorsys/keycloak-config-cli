---
description: Migrate an existing Keycloak realm to configuration as code without exposing secrets or deleting resources.
---

# Migrate an existing realm to configuration as code

This workflow minimizes the risk of accidentally deleting or exposing existing
realm state.

## 1. Inventory ownership

Record which resources are controlled by application teams, identity teams,
Keycloak defaults, or external systems such as LDAP. Decide what the CLI should
own before importing anything.

## 2. Export offline

Use Keycloak's supported export process and protect the output as sensitive
data. Exports can contain users, credentials, client secrets, and key material.
Follow
[Exporting and importing by using the command line](https://www.keycloak.org/server/importExport#_import_export_commands).

## 3. Normalize and review

Use [Normalize a realm export](../guides/normalize-export.md), then manually
review components, users, authentication flows, identity providers, secrets,
and generated IDs. Normalization does not currently cover users and does not
fully cover components.

## 4. Begin conservatively

Keep remote state enabled. Set `import.managed.<resource>=no-delete` where people
or another controller also create objects. Apply to an isolated Keycloak of the
same version first.

## 5. Verify convergence

1. Apply the reviewed configuration.
2. Compare important realm state with the source system.
3. Apply the identical input again.
4. Investigate every unexpected change.
5. Exercise login, token issuance, logout, and application-specific flows.

## 6. Expand management deliberately

Move one resource family at a time from `no-delete` to `full`. The CLI tracks
managed resources in realm attributes when remote state is enabled; its canonical
resource-management behavior is documented in
[`docs/MANAGED.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/docs/MANAGED.md#L1-L74).

Do not disable remote state merely to make cleanup more aggressive. With remote
state disabled, absent entities can be purged even if the CLI did not create
them.
