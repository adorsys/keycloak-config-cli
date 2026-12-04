---
date: 2027-08-19
slug: composite-roles-as-code
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Configuration as Code
  - Security
description: >-
  Configure Keycloak composite realm and client roles with explicit
  dependencies, safe removal semantics, and effective-access verification.
draft: true
---

# Manage composite roles without leaving stale access

A composite role grants the roles associated with it. Removing an association
is therefore an access-control change, not a formatting edit. Verify both the
configured composition and the effective token or authorization result.

<!-- more -->

## Declare every referenced role

```yaml
realm: composite-example
enabled: true
roles:
  realm:
    - name: report-reader
    - name: report-editor
    - name: report-operator
      composite: true
      composites:
        realm:
          - report-reader
          - report-editor
  client:
    reporting-api:
      - name: export-report
clients:
  - clientId: reporting-api
    enabled: true
```

Keep the component roles, composite role, client roles, and client definition
in an import order that makes dependencies explicit. Avoid generated role or
client IDs from another realm.

Keycloak explains realm roles, client roles, and composites in the official
[Assigning permissions using roles and groups](https://www.keycloak.org/docs/latest/server_admin/#assigning-permissions-using-roles-and-groups)
section.

## Empty and omitted composition require review

The project behavior guide records that kccli 6.4.1 and later can clear stale
realm-role composition when the configured composite becomes empty. Read
[Composite realm roles](../../config/composite-realm-roles.md) and test the
exact transition against the release you deploy.

Use an explicit empty list when the desired state is “this role is composite
but has no realm-role associations”:

```yaml
- name: report-operator
  composite: true
  composites:
    realm: []
```

Do not confuse removing the entire role definition with removing its composite
members. The first can request role deletion under the active managed-resource
boundary; the second changes inherited access.

## Verify transitive access

Composite roles can contain realm and client roles, which may themselves be
composite. For a synthetic user:

1. assign only the top-level composite;
2. obtain a token for the relevant client;
3. inspect realm and resource access claims;
4. remove one component role from the composition;
5. re-import and obtain a new token; and
6. prove that the removed permission is absent while the remaining permissions
   still work.

Do not reuse an old access token to verify a removal. Its claims reflect the
authorization state at issuance until it expires or is revoked.

The official Admin REST API exposes composite mappings in
[Role Mapper](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_role_mapper)
and realm-role resources in
[Roles](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_roles).

## Prevent cycles and ambiguous ownership

Review a role graph, not only the edited YAML block. Avoid cycles, duplicated
role names across realm and client namespaces in human discussion, and two
pipelines managing the same composite. Use fully qualified wording such as
“realm role `report-reader`” or “client role `reporting-api/export-report`.”

Roles default to `full` management in kccli 6.6.0. The exact default is
[`application.properties` line 60](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L60).
Test deletion and composition removal independently.

## Evidence

- [Keycloak roles and groups](https://www.keycloak.org/docs/latest/server_admin/#assigning-permissions-using-roles-and-groups)
- [Keycloak Admin REST API: Roles](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_roles)
- [Project composite-role guide](../../config/composite-realm-roles.md)
- [v6.6.0 role management default](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L60)

## Related reading

- [Users, roles, and groups](2027-09-02-users-roles-groups-as-code.md)
- [Managed resources](../../config/managed-resource.md)
- [Safe deletion](2026-12-17-safe-managed-resource-deletion.md)

[Review composite-role transitions](../../config/composite-realm-roles.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="composite_roles_guide" }
[Open Keycloak role docs](https://www.keycloak.org/docs/latest/server_admin/#assigning-permissions-using-roles-and-groups){ .md-button data-analytics-event="source_open" data-analytics-label="composite_roles_keycloak" }
