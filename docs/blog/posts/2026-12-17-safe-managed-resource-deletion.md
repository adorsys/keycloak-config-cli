---
date: 2026-12-17
slug: safe-managed-resource-deletion
authors:
  - kccli-team
categories:
  - Security
tags:
  - Configuration as Code
  - GitOps
  - Security
description: >-
  Prevent unintended Keycloak deletions by combining remote state, no-delete
  modes, pinned versions, backups, and a tested rollout checklist.
draft: true
---

# Delete managed Keycloak resources safely with keycloak-config-cli

Removing a client, role, group, or another managed item from configuration can
cause keycloak-config-cli to delete it from Keycloak. Treat that change like a
production data operation, not a routine formatting edit.

<!-- more -->

!!! info "Evidence reviewed and executable behavior checked on December 3, 2026"

    This guide was reviewed against immutable keycloak-config-cli 6.6.0
    documentation and defaults, plus Keycloak's official import/export and
    Admin REST API documentation. The group-management transitions described
    below were also executed with keycloak-config-cli 6.6.0 and Keycloak
    26.8.1 in a disposable realm. This does not replace testing against the
    reader's own realm, extensions, and deployment topology.

## Understand the two deletion boundaries

keycloak-config-cli exposes two independent controls.

First, each supported `import.managed.<resource>` property accepts `full` or
`no-delete`. `full` permits cleanup of absent resources; `no-delete` prevents
deletion for that family while still allowing configured resources to be
created or updated. The exact contract is in
[v6.6.0 managed-resource lines 65–71](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L65-L71).

Second, `import.remote-state.enabled=true` limits purging to resources that the
CLI previously created and tracked. It is enabled by default in v6.6.0.
Disabling it broadens cleanup to existing entities missing from the import.
Read the exact
[v6.6.0 state-management lines 72–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L72-L74)
and
[default at `application.properties` line 40](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L40).

These settings solve different problems. Remote state narrows *which existing
items* are eligible for cleanup; `no-delete` disables deletion for a resource
family.

## Start with a conservative policy

For a realm being brought under configuration management, keep remote state
enabled and use `no-delete` for families that administrators or other systems
also change:

```properties
import.remote-state.enabled=true
import.managed.group=no-delete
import.managed.role=no-delete
import.managed.client=no-delete
import.managed.component=no-delete
```

Only set properties that exist for your pinned release. In v6.6.0, most
managed families default to `full`, while `client-scope` and `scope-mapping`
default to `no-delete`. Verify the complete list in
[v6.6.0 executable defaults, lines 50–66](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L50-L66).

There is no v6.6.0 global `import.managed=partial` mode. Protection is
configured per supported resource family.

## Review the configuration diff as a deletion request

The tagged documentation explains the rule with groups: omitting the entire
`groups` field leaves groups untouched; including groups manages that family;
and an empty array requests removal of all groups within the active deletion
boundary. See
[v6.6.0 management modes, lines 33–40](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L33-L40).

Before approving a removal, answer all four questions:

1. Is the resource family configured as `full` or `no-delete`?
2. Is remote state enabled in the actual deployment environment?
3. Did keycloak-config-cli previously create and track the target?
4. What depends on the target in Keycloak?

The fourth question matters because deletion is a real Admin API operation.
For example, Keycloak exposes a dedicated
[`DELETE /admin/realms/{realm}/groups/{group-id}` endpoint](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_groups),
and its API returns no representation that could automatically reconstruct the
deleted group.

## Use a pinned, read-only import command

Run the exact release pair you tested and mount configuration read-only:

```bash
docker run --rm \
  -e KEYCLOAK_URL="https://keycloak.example.com" \
  -e KEYCLOAK_USER="${KEYCLOAK_USER}" \
  -e KEYCLOAK_PASSWORD="${KEYCLOAK_PASSWORD}" \
  -e IMPORT_FILES_LOCATIONS='/config/*' \
  -e IMPORT_REMOTE_STATE_ENABLED='true' \
  -e IMPORT_MANAGED_GROUP='no-delete' \
  -v "$PWD/realms:/config:ro" \
  adorsys/keycloak-config-cli:6.6.0-26.8.1
```

The base command and environment-variable convention come from the pinned
[v6.6.0 Docker quick start](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L41-L53).
Pass credentials through your deployment platform's secret mechanism; do not
commit them or place literal passwords in deployment manifests.

## Test one intentional deletion

Use a disposable or non-production realm containing a uniquely named test
resource:

1. Import the resource with remote state enabled and its family set to `full`.
2. Run the same import again and confirm the resource remains correct.
3. Remove only that resource from configuration.
4. Run the import and confirm only the intended resource was deleted.
5. Repeat with the family set to `no-delete` and confirm the absent resource is
   preserved.
6. Record the tested keycloak-config-cli image, Keycloak image, configuration,
   and result with the production change.

### Verified transition and an important state boundary

The December 3 validation used these exact images:

- `adorsys/keycloak-config-cli@sha256:1fafe0823820981c5d33d0e7682a27a817f4a178ab6933387a5c2fca366f92f2`
  (`6.6.0-26.8.1`)
- `quay.io/keycloak/keycloak@sha256:3f3c5f8e03c614774b4bd9173b88391fefa4153bfc010d8012d59ad825377332`
  (`26.8.1`)

In a disposable realm, the test produced these Admin API results:

1. Importing `managed-test-group` with remote state enabled and `group=full`
   created the group.
2. Importing `groups: []` with `group=no-delete` preserved the same group ID.
3. Changing that already-empty import to `group=full` did **not** delete the
   preserved group.
4. Importing the group again under `full`, followed immediately by
   `groups: []` under `full`, deleted it; the groups endpoint returned `[]`.

This observed sequence means you must not assume that changing a family from
`no-delete` to `full` retroactively deletes resources omitted during earlier
`no-delete` runs. Establish the resource under the intended ownership mode and
test the exact transition before relying on cleanup. The exact inputs,
version digests, relevant settings, and observations are recorded in
[the managed-deletion validation record](../../contributing/validation/2026-12-03-managed-resource-deletion.md).

Do not infer safety from a successful process exit alone. Verify the intended
resource and its related clients, roles, groups, flows, or components in
Keycloak after the run.

## Back up the database, not only the realm JSON

Keycloak explicitly warns that realm export has backup and restore
limitations. Exports omit user and admin events, persisted sessions, workflow
state, and revoked tokens, and consistency is not guaranteed unless all nodes
are stopped. Read the official warning in
[Keycloak's import/export guide](https://www.keycloak.org/server/importExport).

Use a database backup and restore procedure appropriate to your database and
Keycloak topology before a high-impact cleanup. A realm export can still help
with review, but it is not a complete rollback plan.

## Production gate

Proceed only when every item is true:

- [ ] The deployed image pair is pinned and matches the tested pair.
- [ ] The effective remote-state and managed-resource settings were captured.
- [ ] The deletion was reproduced in non-production.
- [ ] Dependencies and affected administrators were identified.
- [ ] A database restore procedure was tested and is available.
- [ ] Post-import checks name the exact resources that must remain and vanish.

If any item is uncertain, keep the affected family on `no-delete`.

## Evidence

- [keycloak-config-cli v6.6.0 resource-management contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L27-L74)
- [keycloak-config-cli v6.6.0 executable defaults](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L40-L66)
- [Executable managed-deletion validation record](../../contributing/validation/2026-12-03-managed-resource-deletion.md)
- [Keycloak import/export backup warning](https://www.keycloak.org/server/importExport)
- [Keycloak Admin REST API: Groups](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_groups)

## Related reading

- [Managed resources and deletion behavior](../../config/managed-resource.md)
- [Migrate an existing realm safely](../../use-cases/migrate-existing-realm.md)
- [Startup import or keycloak-config-cli](2026-12-03-keycloak-startup-import-vs-keycloak-config-cli.md)

[Review every managed-resource default](../../config/managed-resource.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="safe_deletion_managed_defaults" }
[Open the pinned v6.6.0 contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L27-L74){ .md-button data-analytics-event="source_open" data-analytics-label="safe_deletion_v660_managed" }
