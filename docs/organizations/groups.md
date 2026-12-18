---
description: Import the groups of a Keycloak organization, their members and sub-groups, on Keycloak 26.6 and later.
---

# Organization Groups

Keycloak 26.6 and later support groups that belong to one organization. Declare
them under `groups` of an organization. Organization groups are imported by
keycloak-config-cli releases after 6.6.0.

```yaml
organizations:
  - alias: acme
    members:
      - username: alice
      - username: bob
    groups:
      - name: engineering
        description: Engineering
        attributes:
          cost-center: ["42"]
        members: [alice]
        subGroups:
          - name: backend
            members: [bob]
      - name: sales
```

`description`, `attributes`, `members` and `subGroups` are optional. Members are
usernames, and every member of a group must also be a member of the
organization.

## What a declaration changes

Groups are matched by name below their parent group.

A property that is missing or `null` isn't declared, and keycloak-config-cli
leaves it as it is in Keycloak. That includes `groups` itself: an organization
without `groups`, or with `groups:` and no value, keeps all of its groups.

With `import.managed.organization=full`, the default:

- groups that aren't declared on a level whose list is declared are deleted;
- users that aren't listed in a group's `members` leave the group;
- `groups: []` removes all groups of the organization.

With `import.managed.organization=no-delete`, groups are only created and
members only added. Nothing is deleted or removed.

## Limits

keycloak-config-cli doesn't manage role mappings of organization groups, so
`realmRoles` and `clientRoles` aren't available on them.

On Keycloak versions before 26.6, declared organization groups are skipped with
a warning, and the rest of the organization is imported.

The source reference is
[`docs/ORGANIZATION_GROUPS.md`](https://github.com/adorsys/keycloak-config-cli/blob/ae9f840af37df00998523f6f8b784a889927de2c/docs/ORGANIZATION_GROUPS.md).
Keycloak describes organization groups in
[Managing organizations](https://www.keycloak.org/docs/latest/server_admin/#_managing_organizations).
