---
title: Complete Configuration Reference
description: Find every supported keycloak-config-cli runtime property, environment variable, executable default, authentication setting, and import control.
---

# Configuration reference

This page is the consolidated runtime reference for keycloak-config-cli. Every
setting can be passed as a command-line option (`--keycloak.url=...`) or through
Spring Boot's relaxed environment-variable binding (`KEYCLOAK_URL=...`). In an
environment variable, remove hyphens and replace dots with underscores.

The defaults below come from the executable
[`application.properties`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/resources/application.properties#L11-L66),
not from older README tables. The complete source snapshot is published as
[Executable runtime defaults](runtime-defaults.md).

## Keycloak connection and authentication

| Property | Environment variable | Default | Purpose |
| --- | --- | --- | --- |
| `keycloak.url` | `KEYCLOAK_URL` | required | Keycloak base URL, including any context path. |
| `keycloak.version` | `KEYCLOAK_VERSION` | build's Keycloak version | Explicit server version, especially useful when server-info lookup is skipped. |
| `keycloak.login-realm` | `KEYCLOAK_LOGINREALM` | `master` | Realm used to obtain the administrative token. |
| `keycloak.user` | `KEYCLOAK_USER` | `admin` | Username for the password grant. |
| `keycloak.password` | `KEYCLOAK_PASSWORD` | — | Password for the password grant. |
| `keycloak.client-id` | `KEYCLOAK_CLIENTID` | `admin-cli` | Client used for authentication. |
| `keycloak.client-secret` | `KEYCLOAK_CLIENTSECRET` | empty | Client secret; normally used with `client_credentials`. |
| `keycloak.client-assertion-file` | `KEYCLOAK_CLIENTASSERTIONFILE` | — | File supplying a signed JWT client assertion. It is read for every authentication request. |
| `keycloak.grant-type` | `KEYCLOAK_GRANTTYPE` | `password` | OAuth grant type, commonly `password` or `client_credentials`. |
| `keycloak.authorization` | `KEYCLOAK_AUTHORIZATION` | — | Pre-acquired raw bearer token. No refresh is performed. |
| `keycloak.ssl-verify` | `KEYCLOAK_SSLVERIFY` | `true` | Verify the server TLS certificate. |
| `keycloak.http-proxy` | `KEYCLOAK_HTTPPROXY` | — | HTTP proxy URL. |
| `keycloak.connect-timeout` | `KEYCLOAK_CONNECTTIMEOUT` | `10s` | TCP connection timeout. |
| `keycloak.read-timeout` | `KEYCLOAK_READTIMEOUT` | `10s` | HTTP response read timeout. |
| `keycloak.skip-server-info` | `KEYCLOAK_SKIPSERVERINFO` | `false` | Skip `/admin/serverinfo`; normally required when logging in outside `master`. |

The authentication fields and precedence are implemented by
[`KeycloakConfigProperties`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/java/de/adorsys/keycloak/config/properties/KeycloakConfigProperties.java#L34-L117).
See [Authentication](../guides/authentication.md) for working combinations.

## TLS and mutual TLS

| Property | Default |
| --- | --- |
| `keycloak.tls.keystore-path` | — |
| `keycloak.tls.keystore-password` | — |
| `keycloak.tls.keystore-type` | `PKCS12` |
| `keycloak.tls.truststore-path` | — |
| `keycloak.tls.truststore-password` | — |
| `keycloak.tls.truststore-type` | `PKCS12` |

The keystore supplies a client certificate and private key; the truststore
supplies trusted certificate authorities. Keep `keycloak.ssl-verify=true` in
production and configure trust explicitly rather than disabling verification.

## Availability check

| Property | Default | Purpose |
| --- | --- | --- |
| `keycloak.availability-check.enabled` | `false` | Retry until Keycloak can be contacted or the timeout expires. |
| `keycloak.availability-check.timeout` | `120s` | Overall wait limit. |
| `keycloak.availability-check.retry-delay` | `2s` | Delay between attempts. |

The defaults are bound in
[`KeycloakAvailabilityCheck`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/java/de/adorsys/keycloak/config/properties/KeycloakConfigProperties.java#L251-L279).

## Import input and execution

| Property | Default | Purpose |
| --- | --- | --- |
| `import.files.locations` | required | One or more files, URLs, ZIP resources, or Ant-style patterns. |
| `import.files.excludes` | empty | Ant-style patterns excluded from discovery. |
| `import.files.include-hidden-files` | `false` | Include hidden files. |
| `import.files.code-point-limit` | `104857600` | Maximum parsed document size in Unicode code points. |
| `import.validate` | `true` | Validate imported representations. |
| `import.parallel` | `false` | Enable parallel processing where supported. |
| `import.dry-run` | `false` | Preview the creates, updates and deletes of a realm import without applying them. See [Dry-run plans](../guides/dry-run.md). |
| `import.cache.enabled` | `true` | Use checksums to avoid reprocessing unchanged input. |
| `import.cache.key` | `default` | Logical key used for checksum state. |

See [Import files](../guides/import-files.md) for patterns and ordering advice.

## Variable substitution

| Property | Default |
| --- | --- |
| `import.var-substitution.enabled` | `false` |
| `import.var-substitution.nested` | `true` |
| `import.var-substitution.undefined-is-error` | `true` |
| `import.var-substitution.prefix` | `$(` |
| `import.var-substitution.suffix` | `)` |
| `import.var-substitution.script-evaluation-enabled` | `false` |

Substitution happens in the CLI process, so environment variables and mounted
files must exist where the CLI runs. JavaScript evaluation is separately opt-in.
Start with [Variable substitution](../variable-substitution/overview.md).

## State, checksums, and update behavior

| Property | Default | Purpose |
| --- | --- | --- |
| `import.remote-state.enabled` | `true` | Limit cleanup to resources previously tracked by the CLI. |
| `import.remote-state.encryption-key` | — | Encrypt stored remote state when configured. |
| `import.remote-state.encryption-salt` | built-in hex value | Salt used with encrypted state; set your own when enabling encryption. |
| `import.behaviors.checksum-with-cache-key` | `true` | Store a checksum per cache key rather than per import file. |
| `import.behaviors.checksum-changed` | `continue` | `continue` reimports changed input; `fail` aborts. |
| `import.behaviors.user-update-ignored-properties` | `attributes` | User properties omitted from updates; supply an empty collection only after testing the consequences. |
| `import.behaviors.sync-user-federation` | `false` | Trigger user-federation synchronization. |
| `import.behaviors.remove-default-role-from-user` | `false` | Permit removal of the realm's default role from users. |
| `import.behaviors.skip-attributes-for-federated-user` | `false` | Avoid read-only conflicts by not updating attributes of federated users. |
| `import.users.merge-roles` | `false` | Add missing user realm roles without removing unspecified roles. |
| `import.users.merge-groups` | `false` | Add missing user groups without removing unspecified groups. |

Remote-state defaults and validation are defined in
[`ImportRemoteStateProperties`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/java/de/adorsys/keycloak/config/properties/ImportConfigProperties.java#L536-L565).
Read [Managed resources](../config/managed-resource.md) before disabling remote
state or changing a resource to full management.

## Managed-resource modes

The `import.managed.<resource>` settings accept `full` or `no-delete`.

| Property | Shipped default |
| --- | --- |
| `import.managed.required-action` | `full` |
| `import.managed.group` | `full` |
| `import.managed.sub-group` | `full` |
| `import.managed.client-scope` | `no-delete` |
| `import.managed.scope-mapping` | `no-delete` |
| `import.managed.client-scope-mapping` | `full` |
| `import.managed.component` | `full` |
| `import.managed.sub-component` | `full` |
| `import.managed.authentication-flow` | `full` |
| `import.managed.identity-provider` | `full` |
| `import.managed.identity-provider-mapper` | `full` |
| `import.managed.role` | `full` |
| `import.managed.client` | `full` |
| `import.managed.client-authorization-resources` | `full` |
| `import.managed.client-authorization-policies` | `full` |
| `import.managed.client-authorization-scopes` | `full` |
| `import.managed.message-bundles` | `full` |
| `import.managed.organization` | `full` |
| `import.managed.workflow` | `full` |

`full` is the bound default. The shipped properties file overrides
`client-scope` and `scope-mapping` to `no-delete`; therefore consult the
executable defaults for the release you run. The complete bound list is in
[`ImportManagedProperties`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/java/de/adorsys/keycloak/config/properties/ImportConfigProperties.java#L163-L260).

## Protected roles

| Property | Default | Purpose |
| --- | --- | --- |
| `import.protected-roles.mode` | `add` | `add` combines configured protection with built-ins; `replace` uses only configured protection. |
| `import.protected-roles.realm-roles` | empty | Realm role names never updated, deleted, or composite-synchronized. |
| `import.protected-roles.client-roles.<clientId>` | empty | Protected roles for a client; `*` protects all roles. |

Use YAML or properties for client IDs containing punctuation because environment
variable relaxed binding can alter map keys. The authoritative semantics are in
[`ImportProtectedRolesProperties`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/java/de/adorsys/keycloak/config/properties/ImportConfigProperties.java#L567-L622).

## Logging and external configuration

| Property | Default | Purpose |
| --- | --- | --- |
| `logging.level.root` | `info` | Root log level. |
| `logging.level.keycloak-config-cli` | root level | CLI component logging. |
| `logging.level.http` | root level | HTTP wire logging; use carefully. |
| `logging.level.realm-config` | root level | At `trace`, may reveal sensitive realm configuration. |
| `spring.profiles.active=json-log` | — | Emit structured JSON logs. |
| `spring.config.import=configtree:/run/secrets/` | — | Load properties from mounted files such as `/run/secrets/keycloak.password`. |

Spring Boot documents the exact
[external-configuration precedence](https://docs.spring.io/spring-boot/reference/features/external-config.html)
and [config tree](https://docs.spring.io/spring-boot/reference/features/external-config.html#features.external-config.files.configtree)
behavior.

## Normalization

The default `run.operation` is `IMPORT`. Set it to `NORMALIZE` to transform a
full Keycloak export into a smaller configuration, or select
`ORGANIZATION_INVITATIONS` for the separate email-sending invitation workflow.

| Property | Default | Purpose |
| --- | --- | --- |
| `normalization.files.input-locations` | required | Export files to normalize. |
| `normalization.files.excludes` | empty | Excluded patterns. |
| `normalization.files.include-hidden-files` | `false` | Include hidden files. |
| `normalization.files.output-directory` | required | Destination directory. |
| `normalization.files.code-point-limit` | `104857600` | Maximum parsed document size. |
| `normalization.output-format` | `YAML` | `YAML` or `JSON`. |
| `normalization.fallback-version` | — | Baseline version used if the export's version has no bundled baseline. |
| `normalize.version` | build's Keycloak version | Explicit comparison version. |
| `organization-invitations.file` | required for the invitation operation | Dedicated YAML or JSON invitation request file. |
| `organization-lock.directory` | `keycloak-config-cli-organization-locks` under the Java temporary directory | Lock directory shared by jobs that send invitations or remove organizations. See [Organization invitations](../organizations/invitations.md#run-jobs-side-by-side). |

See [Normalize an export](../guides/normalize-export.md) and Keycloak's official
[realm export documentation](https://www.keycloak.org/server/importExport#_exporting_a_specific_realm).
For the side-effect boundaries of the invitation operation, see
[Organization invitations](../organizations/invitations.md).

## Source policy

This reference targets source commit
[`fbe9efc8`](https://github.com/adorsys/keycloak-config-cli/tree/fbe9efc857cab9d003288c1931295895cff9b217).
For another release, select its tag and inspect the same property files. Keycloak
realm fields themselves are versioned by Keycloak; use the matching
[Keycloak Admin REST representation](https://www.keycloak.org/docs-api/latest/rest-api/index.html#RealmRepresentation)
as the upstream model.
