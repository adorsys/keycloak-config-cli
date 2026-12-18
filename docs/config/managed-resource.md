---
description: Control which managed Keycloak resources may be reconciled or deleted during an import.
---

# Managed resources and deletion behavior

keycloak-config-cli reconciles selected Keycloak resource families. For those
families, an item that is absent from the imported configuration can be
deleted. The deletion boundary is controlled by two independent settings:

1. `import.managed.<resource>` selects `full` or `no-delete` behavior for a
   resource family.
2. `import.remote-state.enabled` controls whether deletion is limited to
   resources previously tracked by keycloak-config-cli.

The immutable v6.6.0 sources describe the
[managed-resource contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L27-L74)
and the
[executable defaults](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L40-L66).

## Management modes

Each supported `import.managed.<resource>` setting accepts one of these values:

| Value | Effect |
| --- | --- |
| `full` | Reconcile the resource family, including deletion when an existing item is absent from the imported configuration. |
| `no-delete` | Create or update configured items without deleting absent items in that resource family. |

There is no global `import.managed` switch and no `partial`, `create-only`,
`update-only`, or `delete-only` mode in the v6.6.0 configuration contract.

For example, preserve groups that are not present in the import:

```properties
import.managed.group=no-delete
```

The v6.6.0 defaults are:

| Resource setting | Default |
| --- | --- |
| `authentication-flow` | `full` |
| `group` | `full` |
| `required-action` | `full` |
| `client-scope` | `no-delete` |
| `scope-mapping` | `no-delete` |
| `client-scope-mapping` | `full` |
| `component` | `full` |
| `sub-component` | `full` |
| `identity-provider` | `full` |
| `identity-provider-mapper` | `full` |
| `role` | `full` |
| `client` | `full` |
| `client-authorization-resources` | `full` |
| `client-authorization-policies` | `full` |
| `client-authorization-scopes` | `full` |
| `message-bundles` | `full` |
| `workflow` | `full` |

Always check the defaults for the exact version you deploy. The table above is
derived from
[v6.6.0 `application.properties` lines 50–66](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L50-L66).

## When a resource family is managed

The tagged documentation uses groups to explain the boundary:

- omitting the `groups` field leaves groups untouched;
- supplying groups makes the group family managed;
- supplying an empty group array requests deletion of all groups within the
  applicable deletion boundary.

See the exact
[v6.6.0 management-mode explanation](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L33-L40).

Some Keycloak-created defaults must be represented in configuration because
the CLI cannot always distinguish them from administrator-created resources.
The tagged resource table calls out required actions, components,
sub-components, authentication flows, and the default authorization resource:
[v6.6.0 supported resources, lines 42–63](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L42-L63).

### Preserve subgroups under a configured parent

Versions that include the [subgroup fix in #1868](https://github.com/adorsys/keycloak-config-cli/pull/1868)
apply `import.managed.sub-group` independently of `import.managed.group`.
Keep the top-level parent in the import and set `import.managed.sub-group=no-delete`
to preserve its existing subgroups that are omitted from the import. Use
`import.managed.group=no-delete` to preserve an omitted top-level parent.

## Remote state

`import.remote-state.enabled=true` is the v6.6.0 default. With it enabled,
keycloak-config-cli documents that purging is limited to resources it created
and tracked previously. With it disabled, existing entities absent from the
import can be purged even when the CLI did not create them. See
[v6.6.0 state-management lines 72–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L72-L74).

Keep remote state enabled unless you have deliberately tested the broader
deletion boundary. Remote state is stored as realm attributes, as described in
[v6.6.0 lines 6–9](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L6-L9).

## Production safety checklist

Before switching a resource family from `no-delete` to `full`, or before
removing an item from configuration:

1. Pin the keycloak-config-cli and Keycloak image versions.
2. Read the managed defaults for that exact keycloak-config-cli release.
3. Keep `import.remote-state.enabled=true` unless broader deletion is intended.
4. Test the same removal in a non-production realm.
5. Verify the target and related resources after the import.
6. Use a database backup procedure appropriate to your Keycloak deployment.

Keycloak warns that realm export has limitations as a backup and restore
mechanism: it omits persisted sessions, workflow state, revoked tokens, and
event data. Read the exact official warning in
[Keycloak's import/export guide](https://www.keycloak.org/server/importExport).

## Related documentation

- [Configuration reference](../reference/configuration.md)
- [Runtime defaults](../reference/runtime-defaults.md)
- [Migrate an existing realm safely](../use-cases/migrate-existing-realm.md)
