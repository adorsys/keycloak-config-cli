# Organization invitations

Keycloak 26.5 and newer provide persistent organization invitations. Creating or renewing an invitation sends
email, so keycloak-config-cli handles invitations as a separate, explicitly selected operation rather than as
part of ordinary declarative realm import.

Ordinary imports remain invitation-neutral: they do not create, renew, resend, or delete invitations.
When `import.managed.organization=full` reconciles an organization list, the import fails without changing
any organization if an omitted organization has pending or expired invitations, because Keycloak deletes the
invitations with the organization. The error names those organizations. Add them to the import, or delete their invitations
in Keycloak and run the import again. Omitted organizations without invitations are still removed.

CLI processes sharing a lock directory serialize invitation batches and organization cleanup for the same
organization. The default directory is `keycloak-config-cli-organization-locks` under the Java temporary
directory; the CLI creates it readable only by its own user and refuses it if another user owns it. For separate
containers or hosts, set `ORGANIZATION_LOCK_DIRECTORY` to the same mounted directory on a filesystem that
supports cross-process file locks, or serialize the jobs in your deployment. Use a directory writable by the CLI
and keep its lock files in place while jobs are running. An ordinary import with
`import.managed.organization=full` also takes this lock before it removes an omitted organization, and fails if
the directory is not writable. Coordinate direct Keycloak actions and external invitation writers separately,
since they do not participate in the CLI lock.

## Run the operation

Create a dedicated YAML or JSON file:

```yaml
realm: example
organization: acme
invitations:
  - email: new.member@example.com
    firstName: New
    lastName: Member
    clientId: invitation-portal # Keycloak 26.8 and newer
    existing: skip
    expired: skip
```

Run the packaged JAR with the invitation operation selected explicitly:

```bash
java -jar ./target/keycloak-config-cli.jar \
  --run.operation=ORGANIZATION_INVITATIONS \
  --organization-invitations.file=./organization-invitations.yaml \
  --keycloak.url=http://localhost:8080 \
  --keycloak.user=admin \
  --keycloak.password=admin123
```

For Docker, use `RUN_OPERATION=ORGANIZATION_INVITATIONS` and
`ORGANIZATION_INVITATIONS_FILE=/config/organization-invitations.yaml`, and mount the file at that location.

## Input fields

| Field | Required | Meaning |
|-------|----------|---------|
| `realm` | yes | Realm containing the organization. |
| `organization` | yes | Organization alias. Server-generated organization IDs are not accepted. |
| `invitations` | yes | Non-empty list of invitation requests. |
| `email` | yes | Invitee email. Comparison is trimmed and case-insensitive. |
| `firstName`, `lastName` | no | Names used by Keycloak for a new-user invitation. |
| `clientId` | no | Client used as the invitation target on Keycloak 26.8 and newer. The CLI validates that it exists and is enabled. |
| `existing` | no | Policy for a pending invitation. The only supported and default value is `skip`. |
| `expired` | no | Policy for an expired invitation. The only supported and default value is `skip`. |

Policy names are case-insensitive. Duplicate email addresses in one input file are rejected after trimming and
case-folding.

## Repeat and lifecycle behavior

- A new email address creates one invitation and sends one email.
- A pending invitation is skipped. The operation does not resend it.
- An expired invitation is skipped. Renewal is deliberately outside this operation because replacing the
  persistent record requires an explicit delete before sending another email.
- A user who is already a member of the organization is skipped without sending email.
- Invitations absent from the file are never deleted.
- The operation does not claim ownership of invitations created through the Admin Console or another system.

The command exits non-zero when the realm or organization does not exist, organizations are disabled, the
organization is disabled, the client is invalid, email delivery fails, or Keycloak rejects the request.
The CLI validates email addresses and configured clients for the whole file before sending any invitations. If sending fails
after validation, invitations that were already sent still remain.

## Compatibility

This operation requires Keycloak 26.5.0 or newer. keycloak-config-cli uses a narrow REST compatibility proxy so
the feature does not raise the separately versioned Keycloak Admin Client baseline used for older server builds.
Keycloak 26.5 through 26.7 always use the built-in account client for invitations; omit `clientId` on those
versions. Supplying `clientId` there fails rather than silently targeting the wrong client. Custom invitation
client selection is available on Keycloak 26.8 and newer.
If `keycloak.skip-server-info=true` is used, set `keycloak.version` explicitly so the operation can enforce the
minimum server version.

Invitation creation requires a working realm SMTP configuration. Test automation should route SMTP to a local
mail sink rather than a real mail service.
