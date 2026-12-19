---
title: Preview an Import with Dry-Run
description: Preview the creates, updates and deletes of a keycloak-config-cli realm import against live Keycloak without applying them.
---

# Preview an import with dry-run

Run a realm import with `--dry-run` to see what it would change. The CLI reads
the live configuration and applies the normal import rules, including managed
resources and remote state, but blocks every configuration write and records it
in a plan instead.

```bash
java -jar keycloak-config-cli.jar --dry-run \
  --keycloak.url=http://localhost:8080 \
  --keycloak.user=admin \
  --keycloak.password="$KEYCLOAK_PASSWORD" \
  --import.files.locations=my-realm.json
```

`--import.dry-run=true` and `IMPORT_DRYRUN=true` do the same. Use the same files,
substitution settings and management settings as for the real import, so the
plan matches what the import would do.

```text
Dry-run: planned changes
  realm 'my-realm': ~ UPDATE realm
  realm 'my-realm': - DELETE clients/0c2ebd25-24ae-4512-9e4c-b125b641fbe7
  realm 'my-realm': + CREATE clients (clientId=my-client)
Dry-run plan: 1 to create, 1 to update, 1 to delete. No changes were applied.
```

When the configuration already matches, the CLI prints `Dry-run: no changes`.
A new realm shows as a single create. A planned delete is shown by its Admin
API path, so a deleted client appears with its internal ID rather than its
`clientId`.

## What a dry-run touches

- Login and token requests still reach Keycloak; configuration writes do not.
- The checksum cache is bypassed so drift is detected, and checksums and remote
  state are left unchanged.
- Request bodies and secret values are not logged.
- Dry-run is only available for realm imports. It fails for
  `ORGANIZATION_INVITATIONS` and normalization.

## Exit codes

| Code | Meaning |
| --- | --- |
| `0` | The plan is complete. It may contain changes or be empty. |
| `1` | An error occurred, such as unreadable configuration or a failed request. |
| `2` | The plan is partial: a later stage needs a resource that only exists in the plan, or several files target the same realm. |

For example, binding a flow to a client that the plan would create needs the
client's ID, which Keycloak only assigns on a real import. The CLI names the
stages it could not plan.

The source reference is
[`DRY_RUN.md`](https://github.com/adorsys/keycloak-config-cli/blob/main/docs/DRY_RUN.md).
