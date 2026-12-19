---
title: Organization Invitations
description: Send Keycloak organization invitations through the explicit keycloak-config-cli operation without adding email side effects to ordinary realm imports.
---

# Organization invitations

Organization invitations are an explicit operation, separate from ordinary
realm import, because creating an invitation sends email. A normal
keycloak-config-cli import does not create, renew, resend, or delete
invitations.

!!! warning "Availability on the main branch"

    This operation is documented from keycloak-config-cli source commit
    [`fbe9efc8`](https://github.com/adorsys/keycloak-config-cli/tree/fbe9efc857cab9d003288c1931295895cff9b217).
    At the time of this review, the feature table still marks its kccli version
    as `x.x.x`; do not assume it exists in v6.6.0. Pin the first release tag
    that includes the operation before production use.

## Compatibility and prerequisites

- Keycloak 26.5.0 or newer is required.
- Keycloak 26.5 through 26.7 use the built-in account client; omit `clientId`.
- Keycloak 26.8 or newer supports a custom, enabled invitation `clientId`.
- Organizations must be enabled, and the target organization must exist and be
  enabled.
- The realm needs working SMTP configuration because a new invitation sends
  email.
- When `keycloak.skip-server-info=true`, set `keycloak.version` explicitly so
  the minimum version can be enforced.

Keycloak documents persistent invitation states and lifecycle actions in the
[invitation-management section](https://www.keycloak.org/docs/latest/server_admin/#managing-invitations).
Its exact create behavior and optional `client_id` are documented by the
[Admin REST invitation endpoint](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_post_adminrealmsrealmorganizationsorg_idmembersinvite_user).

## Prepare the invitation file

Use a dedicated YAML or JSON file. The `organization` value is the organization
alias, not its generated ID.

```yaml
realm: example
organization: acme
invitations:
  - email: new.member@example.com
    firstName: New
    lastName: Member
    clientId: invitation-portal
    existing: skip
    expired: skip
```

| Field | Required | Behavior |
| --- | --- | --- |
| `realm` | yes | Realm containing the organization. |
| `organization` | yes | Organization alias; generated IDs are rejected. |
| `invitations` | yes | Non-empty list of invitation requests. |
| `email` | yes | Compared after trimming and case-folding. |
| `firstName`, `lastName` | no | Names for a new-user invitation. |
| `clientId` | no | Enabled target client on Keycloak 26.8 or newer. |
| `existing` | no | Only `skip` is supported and is the default. |
| `expired` | no | Only `skip` is supported and is the default. |

Duplicate email addresses in the same file are rejected after normalization.
The immutable field contract is in
[`ORGANIZATION_INVITATIONS.md` lines 39–53](https://github.com/adorsys/keycloak-config-cli/blob/fbe9efc857cab9d003288c1931295895cff9b217/docs/ORGANIZATION_INVITATIONS.md#L39-L53).

## Run the explicit operation

For the packaged JAR:

```bash
java -jar ./target/keycloak-config-cli.jar \
  --run.operation=ORGANIZATION_INVITATIONS \
  --organization-invitations.file=./organization-invitations.yaml \
  --keycloak.url=http://localhost:8080 \
  --keycloak.user=admin \
  --keycloak.password=admin123
```

For Docker, mount only the dedicated input file and select the operation:

```bash
docker run --rm \
  -e RUN_OPERATION=ORGANIZATION_INVITATIONS \
  -e ORGANIZATION_INVITATIONS_FILE=/config/organization-invitations.yaml \
  -e KEYCLOAK_URL=http://keycloak:8080 \
  -e KEYCLOAK_USER="$KEYCLOAK_USER" \
  -e KEYCLOAK_PASSWORD="$KEYCLOAK_PASSWORD" \
  -v "$PWD/organization-invitations.yaml:/config/organization-invitations.yaml:ro" \
  adorsys/keycloak-config-cli:<released-version-keycloak-version>
```

Do not use an unpinned image in production. Supply credentials through the
deployment platform rather than committing literal values.

## Understand repeat and deletion behavior

- A new address creates one invitation and sends one email.
- A pending invitation is skipped without resending.
- An expired invitation is skipped; this operation does not renew it.
- An existing organization member is skipped without sending email.
- An invitation absent from the input is never deleted.
- The operation does not claim ownership of invitations created elsewhere.

Keycloak deletes an organization's invitations together with the organization.
So with `import.managed.organization=full`, a realm import fails without
deleting anything when an omitted organization has pending or expired
invitations, and the error names those organizations. Add them to the import, or
delete their invitations in Keycloak first. Omitted organizations without
invitations are still removed.

## Run jobs side by side

Keycloak sends the invitation email before it rejects a duplicate, so two jobs
inviting the same address at the same time can send two emails. CLI processes
that share a lock directory take turns per organization, both for invitation
batches and for full-managed organization cleanup.

The default directory is `keycloak-config-cli-organization-locks` under the Java
temporary directory. The CLI creates it readable only by its own user and
refuses it if another user owns it. For separate containers or hosts, set
`ORGANIZATION_LOCK_DIRECTORY` to the same mounted directory on a filesystem that
supports cross-process file locks, or run the jobs one after another. Direct
Keycloak actions and other invitation tools don't take this lock.

This is deliberately not ordinary desired-state reconciliation. Keycloak's
documented resend and delete actions have email and irreversible lifecycle
effects, while the kccli operation supports only safe `skip` policies. See the
immutable
[repeat contract at lines 55–66](https://github.com/adorsys/keycloak-config-cli/blob/fbe9efc857cab9d003288c1931295895cff9b217/docs/ORGANIZATION_INVITATIONS.md#L55-L66).

## Verify safely

1. Configure the test realm to use a local mail sink, not a real mail service.
2. Invite one unique test address.
3. Confirm one invitation record and one captured message.
4. Run the same file again and confirm no second message is sent.
5. Confirm an existing member is skipped.
6. On Keycloak 26.5–26.7, confirm that supplying `clientId` fails instead of
   silently choosing another target.
7. Confirm the process exits non-zero for a missing realm, disabled
   organization, invalid client, SMTP failure, or rejected Keycloak request.

The compatibility and SMTP boundaries are pinned at
[`ORGANIZATION_INVITATIONS.md` lines 68–79](https://github.com/adorsys/keycloak-config-cli/blob/fbe9efc857cab9d003288c1931295895cff9b217/docs/ORGANIZATION_INVITATIONS.md#L68-L79).
