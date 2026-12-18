# Organization groups

Keycloak 26.6 and newer support groups that belong to one organization. Declare them under `groups` of an
organization:

```yaml
organizations:
  - alias: acme
    members:
      - username: alice
    groups:
      - name: engineering
        description: Engineering             # optional; not declared = keep
        attributes:                          # optional; not declared = keep
          cost-center: ["42"]
        members: [alice]                     # optional usernames; must be organization members
        subGroups:                           # optional; not declared = keep the existing sub-groups
          - name: backend
```

- Groups are matched by name below their parent.
- A property that's missing or `null` isn't declared, and keycloak-config-cli leaves it as it is in Keycloak. That
  includes `groups` itself, so `groups:` without a value doesn't remove anything.
- With `import.managed.organization=full` (the default), groups that aren't declared on a level whose list is
  declared are deleted, and users that aren't declared in a group's `members` leave the group. `groups: []` removes
  all groups of the organization.
- With `import.managed.organization=no-delete`, groups and members are only created and added, never deleted or
  removed.
- keycloak-config-cli doesn't manage role mappings of organization groups, so `realmRoles` and `clientRoles` aren't
  available here.
- On Keycloak versions older than 26.6, declared organization groups are skipped with a warning, and the rest of the
  organization is imported.
