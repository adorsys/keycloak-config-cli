# Dry-run mode

Run a realm import with `--dry-run` or `--import.dry-run=true` to preview creates, updates, and deletes.
You can also set `IMPORT_DRYRUN=true`. Use the same import files, substitution settings, and management
settings as for the real import.

```sh
java -jar keycloak-config-cli.jar --dry-run \
  --keycloak.url=http://localhost:8080 \
  --keycloak.user=admin \
  --keycloak.password="$KEYCLOAK_PASSWORD" \
  --import.files.locations=my-realm.json
```

The CLI reads live configuration and evaluates the normal import rules, including managed-resource and
remote-state settings. It bypasses the checksum cache to detect drift and leaves the checksum and remote
state unchanged. Authentication requests still reach Keycloak. The CLI intercepts configuration writes,
logs the requested operation and its target, and omits request bodies and secret values from the plan.

```text
Dry-run: planned changes
  realm 'my-realm': ~ UPDATE realm
  realm 'my-realm': + CREATE clients (clientId=my-client)
Dry-run plan: 1 to create, 1 to update, 0 to delete. No changes were applied.
```

If the configuration matches the server, the CLI prints `Dry-run: no changes`. A new realm is shown as a
single create, including its configuration. For an existing realm, entries describe the Admin API operations
selected by the importer. Keycloak checks write permissions and validates the actual mutations during a real
import.

## Exit codes

| Code | Meaning |
| --- | --- |
| `0` | Planning completed. The plan can contain changes or be empty. |
| `1` | The CLI encountered an error, such as unreadable configuration or a failed server request. |
| `2` | The plan is partial. The CLI identifies stages that depend on a planned creation or imports that need to replay changes from earlier files for the same realm. |

For example, a client's creation can be planned before the server has assigned an ID, but a later operation
that binds a flow to that client may need that ID. Plan files together to use the usual import ordering, and
review any stages reported as incomplete. The option applies to realm imports.
