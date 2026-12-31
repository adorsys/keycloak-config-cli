# Import report

Set `--import.report.file` (or `IMPORT_REPORT_FILE`) to get a JSON file that lists what a realm import changed in
Keycloak. The report is also written when the import fails, so a pipeline can keep it as an artifact and see which
realms were processed and where the import stopped.

```sh
java -jar keycloak-config-cli.jar \
  --keycloak.url=http://localhost:8080 \
  --keycloak.user=admin \
  --keycloak.password="$KEYCLOAK_PASSWORD" \
  --import.files.locations='realms/*.json' \
  --import.report.file=reports/import.json
```

With Docker, mount the directory of the report, not the file itself, and make sure the user of the container can write
to it.

The CLI creates missing directories and removes the report of an earlier run before it starts. If the report cannot be
written there, the import fails before it changes anything. Without the option, nothing changes.

The report covers applied changes only, so the option cannot be combined with a [dry run](DRY_RUN.md).

## Example

The first realm was unchanged since the last import. The import of the second realm created a client, but Keycloak
refused a component. The third realm was not reached.

```json
{
  "formatVersion": 1,
  "result": "failed",
  "startedAt": "2027-01-04T08:15:03.030Z",
  "finishedAt": "2027-01-04T08:15:05.060Z",
  "summary": { "created": 1, "updated": 1, "deleted": 0, "failed": 1 },
  "realms": [
    {
      "realm": "customers",
      "source": "file:/config/customers.json",
      "result": "skipped",
      "skipReason": "checksum-unchanged",
      "resources": {}
    },
    {
      "realm": "employees",
      "source": "file:/config/employees.json",
      "result": "failed",
      "failedStage": "components",
      "resources": {
        "client": { "created": 1, "updated": 0, "deleted": 0, "failed": 0 },
        "component": { "created": 0, "updated": 0, "deleted": 0, "failed": 1 },
        "realm": { "created": 0, "updated": 1, "deleted": 0, "failed": 0 }
      }
    },
    {
      "realm": "partners",
      "source": "file:/config/partners.json",
      "result": "not-started",
      "resources": {}
    }
  ]
}
```

## Result

`result` is `success` or `failed`. The exit codes of the CLI stay the same, except that it exits with `1` if the import
was successful but the report could not be written.

`realms` has one entry for each realm in each import file, in the order of the import. If the CLI fails before the first
realm, for example because a file is invalid, the list is empty. Its `result` is one of:

| Result        | Meaning                                                                                                          |
|---------------|------------------------------------------------------------------------------------------------------------------|
| `changed`     | The import was successful and changed something.                                                                 |
| `unchanged`   | The import compared the resources with Keycloak and had nothing to change.                                       |
| `skipped`     | The checksum of the import is the same as last time. The resources were **not** compared with Keycloak, so changes made in Keycloak since then are not noticed. |
| `failed`      | The import stopped here. `failedStage` names the step. `resources` lists the changes made before the failure. They are not rolled back. |
| `not-started` | An earlier realm failed, so this one was not imported.                                                           |

## Counts

`resources` counts the changes by resource type, such as `client`, `client-role` or `group`. Types without changes are
left out. `summary` is the total of all realms.

| Count     | Meaning                                                                                                              |
|-----------|----------------------------------------------------------------------------------------------------------------------|
| `created` | The resource is new.                                                                                                 |
| `updated` | Keycloak accepted an update of an existing resource.                                                                 |
| `deleted` | The resource was removed.                                                                                            |
| `failed`  | A write in the failed stage that Keycloak refused, or did not answer. If the connection broke, it can still have been applied. |

- Each resource counts once, by its final change. A client that is created and then updated in the same import counts as
  `created`.
- Assignments, such as `user-role-mapping`, `role-composite` or `organization-membership`, count as one `updated` for
  the user, role or organization they belong to, no matter how many were added or removed.
- The executions of an authentication flow count as part of the flow.
- Some resources are written on every import, because the CLI cannot see whether they differ. Examples are users with a
  password in the import file. They count as `updated`.
- Resources that Keycloak creates or deletes on its own, such as the default clients of a new realm, are not counted.
  Neither are the checksum and the remote state that the CLI stores in the realm.
- An import can fail without a `failed` count, for example when a file refers to a role that does not exist.

The report contains the names of realms and the locations of import files, without user names, passwords and query
parameters in URLs. It contains no names of other resources, no error messages, and no request or response bodies. The
error is in the log.

`formatVersion` increases when existing fields change their name or meaning. New fields, stages and resource types can
be added without a new version.
