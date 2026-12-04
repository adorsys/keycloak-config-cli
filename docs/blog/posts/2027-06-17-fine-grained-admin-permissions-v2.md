---
date: 2027-06-17
slug: fine-grained-admin-permissions-v2
authors:
  - kccli-team
categories:
  - Security
tags:
  - Security
  - Configuration as Code
  - Keycloak 26
description: >-
  Configure Keycloak fine-grained admin permissions V2 with explicit roles,
  resources, scopes, policies, and least-privilege verification.
draft: true
---

# Configure fine-grained admin permissions V2 as code

Fine-grained admin permissions V2 delegates specific administrative operations
without granting a blanket realm-admin role. That precision makes ordering and
verification more important: a policy can import successfully and still grant
the wrong scope or target.

<!-- more -->

!!! warning "V1 and V2 are different models"

    Keycloak does not automatically translate every V1 permission into V2.
    Recreate and verify the intended V2 grants before retiring a V1 model.

## Read the Keycloak authorization model first

Keycloak documents the V2 resource types, scopes, policies, and evaluation
behavior in
[Delegating realm administration using permissions](https://www.keycloak.org/docs/latest/server_admin/#_fine_grained_permissions).
Use that official model to review the realm configuration; do not infer scope
meaning from a policy name.

## Make dependencies explicit

```yaml
realm: delegated-admin
enabled: true
adminPermissionsEnabled: true
roles:
  realm:
    - name: client-admin
clients:
  - clientId: customer-portal
    enabled: true
  - clientId: admin-permissions
    authorizationSettings:
      policies:
        - name: client-admin-role-policy
          type: role
          config:
            roles: '[{"id":"client-admin","required":true}]'
        - name: manage-customer-portal
          type: scope
          config:
            defaultResourceType: Clients
            resources: '["$customer-portal"]'
            scopes: '["view","manage"]'
            applyPolicies: '["client-admin-role-policy"]'
```

The role, target client, policy, resource reference, and scopes are all visible
in one review. The `admin-permissions` client is system-managed; the project
guide uses its entry as the configuration source for policies and scope
permissions, not as a request to replace the internal client.

Review the complete supported structure in
[Fine-grained admin permissions V2](../../config/fine-grained-admin-permissions-v2.md).

## Test both allowed and denied operations

A least-privilege test needs two identities or two role states:

1. assign `client-admin` to a synthetic delegated administrator;
2. verify that the identity can view and manage `customer-portal`;
3. verify that it cannot manage another client;
4. remove the role and verify the permitted operations are denied;
5. repeat the realm import and run the checks again.

Do not verify only that the policy appears in the Admin Console. Exercise the
actual Admin REST operation using the delegated identity.

## Review policy logic and target references

For every permission, ask:

- Is the resource type correct?
- Does `$customer-portal` resolve to exactly one intended target?
- Are the selected scopes narrower than realm administration?
- Does policy logic behave correctly when multiple policies apply?
- Can the delegated administrator modify the policy that grants its own access?
- What happens when the target client or role is renamed or deleted?

Keycloak's Admin REST reference lists the client and permission endpoints under
[Clients](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_clients).

## Treat enablement as a security change

`adminPermissionsEnabled: true` changes the realm's administration model.
Deploy it through a reviewed change, preserve a tested recovery administrator,
and verify both intended access and intended denial before production rollout.

## Evidence

- [Keycloak fine-grained permissions](https://www.keycloak.org/docs/latest/server_admin/#_fine_grained_permissions)
- [Keycloak Admin REST API: Clients](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_clients)
- [kccli v6.6.0 FGAP V2 fixture, exact lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/test/resources/import-files/fgap-v2-compatibility/00_create_realm_with_authorization_fgap_v2.json#L1-L95)
- [Project FGAP V2 guide](../../config/fine-grained-admin-permissions-v2.md)
- [Compatibility guide](../../compatibility/overview.md)

## Related reading

- [Built-in client roles](../../config/built-in-client-roles.md)
- [Authentication and authorization configuration](../../config/authorization-config-import.md)
- [Safe managed-resource deletion](2026-12-17-safe-managed-resource-deletion.md)

[Review the FGAP V2 example](../../config/fine-grained-admin-permissions-v2.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="fgap_v2_guide" }
[Open Keycloak permissions docs](https://www.keycloak.org/docs/latest/server_admin/#_fine_grained_permissions){ .md-button data-analytics-event="source_open" data-analytics-label="fgap_v2_keycloak" }
