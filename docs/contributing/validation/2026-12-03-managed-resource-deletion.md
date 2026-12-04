---
description: Reproducible Docker evidence for managed-resource full and no-delete behavior against Keycloak 26.8.1.
---

# Managed-resource deletion validation — December 3, 2026

This record supports the scheduled article
`2026-12-17-safe-managed-resource-deletion.md`. It records the inputs,
relevant settings, and outcomes from an executable check in an isolated Docker
network, separately from documentation review.

## Version scope

| Component | Tag | Digest |
| --- | --- | --- |
| keycloak-config-cli | `6.6.0-26.8.1` | `sha256:1fafe0823820981c5d33d0e7682a27a817f4a178ab6933387a5c2fca366f92f2` |
| Keycloak | `26.8.1` | `sha256:3f3c5f8e03c614774b4bd9173b88391fefa4153bfc010d8012d59ad825377332` |

The disposable realm was `codex-doc-validation`; the resource was the group
`managed-test-group`. Remote state remained enabled throughout.

## Inputs

Initial configuration:

```yaml
realm: codex-doc-validation
enabled: true
groups:
  - name: managed-test-group
```

Removal configuration:

```yaml
realm: codex-doc-validation
enabled: true
groups: []
```

Each kccli invocation used the pinned image and these relevant settings:

```text
IMPORT_REMOTE_STATE_ENABLED=true
IMPORT_MANAGED_GROUP=<full|no-delete>
```

State was queried after imports with Keycloak's `kcadm.sh get groups` against
the disposable realm.

## Observations

| Step | Input and mode | Admin API result |
| --- | --- | --- |
| 1 | Group present, `full` | Group created; ID `4b515a9d-0ee2-4f24-9b77-258777221207` returned. |
| 2 | `groups: []`, `no-delete` | Same group ID remained. |
| 3 | `groups: []`, changed to `full` | Group still remained. |
| 4 | Group present, `full` | Group was re-established under the intended full-management transition. |
| 5 | `groups: []`, `full` | Groups endpoint returned `[]`. |

All kccli processes exited successfully. The environment was deleted after the
test. No existing Keycloak container, realm, or Docker network was modified.

## Conclusion

For this exact version pair, `no-delete` preserved an absent tracked group and
`full` deleted a group when the group was present in the preceding full-managed
import. Switching an already-empty configuration from `no-delete` to `full`
did not retroactively remove the preserved group. This is a scoped observation,
not a compatibility claim for other resource families or versions.

The underlying documented modes remain pinned to
[v6.6.0 `MANAGED.md` lines 65–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L65-L74).
