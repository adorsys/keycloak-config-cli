---
date: 2027-09-02
slug: users-roles-groups-as-code
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Configuration as Code
  - Security
description: >-
  Decide whether Keycloak users, role mappings, and group memberships should be
  replaced or merged before multiple systems share identity ownership.
draft: true
---

# Manage users, roles, and groups without ownership collisions

Users are not ordinary static configuration. They change through registration,
federation, account updates, support actions, and application workflows. Before
putting them in a realm file, decide whether Git really owns the user and each
role or group relationship.

<!-- more -->

## Choose the ownership model first

Common models are:

| Model | Git owns | Runtime owns |
| --- | --- | --- |
| Bootstrap only | Initial test/service users | Later attributes, credentials, membership |
| Full managed fixture | All declared synthetic users and mappings | Nothing in that isolated realm |
| Additive grants | Selected role/group additions | Existing runtime mappings |
| External federation | Realm provider configuration | User records in LDAP or another source |

Do not apply a full-managed test fixture model to production users by accident.
Keycloak's official
[User management](https://www.keycloak.org/docs/latest/server_admin/#assembly-managing-users_server_administration_guide)
and
[User storage federation](https://www.keycloak.org/docs/latest/server_admin/#_user-storage-federation)
sections explain the server-side lifecycle.

## Replacement and merge are different contracts

kccli 6.6.0 defaults both merge settings to false:

```properties
import.users.merge-roles=false
import.users.merge-groups=false
```

See the exact
[defaults at lines 48–49](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L48-L49).
With replacement behavior, a configured mapping can remove an existing mapping
that is absent from the file. With merge enabled, declared mappings are added
while existing mappings are preserved.

Use the project [user roles and groups merge guide](../../config/user-roles-groups-merge.md)
to build a version-matched test. Merge is not a general deletion control; it
changes how user mappings are updated.

## Keep credentials out of Git

Do not commit real passwords, recovery codes, OTP secrets, WebAuthn material,
or reset tokens. Prefer runtime user onboarding or a separate credential
provisioning procedure. If a synthetic test user must be bootstrapped, use a
short-lived secret from the execution environment and rotate it immediately.

## Test competing writers

For each user field and mapping, name the writer:

- kccli;
- the user through Account Console;
- an administrator through Admin Console;
- LDAP or another user-storage provider;
- an identity-provider mapper;
- an application or event-driven provisioning service.

If two writers own the same field, define precedence and reconciliation.
Otherwise a successful scheduled import can undo a legitimate runtime change.

## Verify effective access

The Admin REST API can verify stored users, groups, and mappings through
[Users](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_users),
[Groups](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_groups),
and [Role Mapper](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_role_mapper).
Also obtain a fresh token and verify the claims used by the application.

Run four transitions in non-production:

1. create a synthetic user with one role and group;
2. add a runtime-only role and group through a second writer;
3. re-import under replacement behavior and record what remains;
4. repeat under merge behavior and record what remains.

Do not generalize the result across federated and local users without testing
both; provider rules can change which fields are writable.

## Evidence

- [Keycloak user management](https://www.keycloak.org/docs/latest/server_admin/#assembly-managing-users_server_administration_guide)
- [Keycloak user storage federation](https://www.keycloak.org/docs/latest/server_admin/#_user-storage-federation)
- [v6.6.0 user merge defaults](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L48-L49)
- [Project merge behavior guide](../../config/user-roles-groups-merge.md)

## Related reading

- [User partial updates](../../config/user-partial-update.md)
- [User group update behavior](../../config/user-group-update-behavior.md)
- [Composite roles](2027-08-19-composite-roles-as-code.md)

[Review merge behavior](../../config/user-roles-groups-merge.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="users_roles_groups_guide" }
[Open Keycloak user docs](https://www.keycloak.org/docs/latest/server_admin/#assembly-managing-users_server_administration_guide){ .md-button data-analytics-event="source_open" data-analytics-label="users_roles_groups_keycloak" }
