---
date: 2027-09-16
slug: user-profiles-as-code
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Configuration as Code
  - Security
description: >-
  Manage Keycloak user-profile attributes, permissions, validation, and
  unmanaged-attribute policy as a versioned data contract.
draft: true
---

# Treat the Keycloak user profile as a data contract

User-profile configuration controls which attributes exist, who may view or
edit them, and how values are validated. A change can break registration,
account updates, federation, or application claims even when the realm import
succeeds.

<!-- more -->

## Start with the official model

Keycloak documents attribute metadata, permissions, validations, annotations,
groups, and unmanaged attributes in
[Managing user profiles](https://www.keycloak.org/docs/latest/server_admin/#user-profile).
Use that version-matched section as the semantic authority.

## Make permissions and validation visible

```yaml
realm: profile-example
enabled: true
userProfile:
  attributes:
    - name: department
      displayName: Department
      permissions:
        view:
          - admin
          - user
        edit:
          - admin
      validations:
        length:
          min: 1
          max: 80
      annotations:
        inputType: text
```

The field name is an API contract. Renaming it can create a new attribute while
leaving old user data behind. Review migration, token mapping, federation, and
application consumers before changing a name or type.

## Default values are not a data migration plan

The project documents version-specific default-value behavior in
[User profile default values](../../config/user-profile-default-values.md).
Test whether a default applies to new registrations, existing users, and Admin
API updates in the target Keycloak version. Do not claim that adding a default
backfills every existing user without executable evidence.

If existing records need transformation, plan an explicit, auditable data
migration and verify counts before and after it.

## Decide how unmanaged attributes behave

Keycloak can permit, restrict, or reject attributes not declared in the user
profile. This affects older clients, federated providers, Admin API callers, and
custom extensions. Review the upstream unmanaged-attribute policy in the
[user-profile section](https://www.keycloak.org/docs/latest/server_admin/#user-profile)
and the project's
[unmanaged attributes guide](../../config/user-profile-unmanaged-attributes.md).

Test one declared attribute and one undeclared attribute through every writer
that matters: registration, Account Console, Admin Console, Admin REST, and
federation.

## Verify more than the stored representation

After import:

1. query the realm user-profile configuration;
2. register or create a synthetic user with valid values;
3. prove invalid values are rejected with the expected message;
4. verify user and administrator edit permissions independently;
5. obtain a fresh token and verify any mapped claims; and
6. repeat the import and tests.

Keycloak exposes the user-profile configuration through the official Admin REST
[Users resource](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_users)
and realm UI. The exact endpoint varies with the server API version; use the
version-matched REST index.

## Protect sensitive attributes

Do not make an attribute user-visible or user-editable merely because it is
needed in a token. Treat employee identifiers, entitlement flags, organization
metadata, and recovery information according to their real sensitivity. Review
who can edit a value separately from who can view it.

## Evidence

- [Keycloak user profiles](https://www.keycloak.org/docs/latest/server_admin/#user-profile)
- [Keycloak Admin REST API: Users](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_users)
- [kccli v6.6.0 unmanaged-attributes fixture, exact lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/test/resources/import-files/user-profile/05_create_realm_with_unmanaged_attributes.json#L1-L80)
- [Project user-profile defaults guide](../../config/user-profile-default-values.md)
- [Project unmanaged-attributes guide](../../config/user-profile-unmanaged-attributes.md)

## Related reading

- [User partial updates](../../config/user-partial-update.md)
- [Users, roles, and groups](2027-09-02-users-roles-groups-as-code.md)
- [Compatibility testing](2027-02-18-compatibility-testing-before-keycloak-upgrade.md)

[Review user-profile guidance](../../config/user-profile-default-values.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="user_profiles_guide" }
[Open Keycloak profile docs](https://www.keycloak.org/docs/latest/server_admin/#user-profile){ .md-button data-analytics-event="source_open" data-analytics-label="user_profiles_keycloak" }
