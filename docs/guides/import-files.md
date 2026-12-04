---
description: Discover, order, and import JSON or YAML Keycloak realm configuration files.
---

# Discover and import configuration files

keycloak-config-cli accepts JSON and YAML realm representations derived from the
Keycloak export model. Keep them small: remove generated UUIDs and fields that
only restate Keycloak defaults.

## Location patterns

`import.files.locations` accepts local files, URLs, ZIP resources, and Spring
resource patterns. The supported Ant-style tokens are:

| Token | Meaning |
| --- | --- |
| `?` | one character |
| `*` | zero or more characters within one path segment |
| `**` | zero or more directories |
| `{name:regex}` | a regular-expression path variable |

Examples:

```text
/config/*.yaml
/config/**/*.json
https://config.example/realm.json
zip:file:/config/realms.zip!/**/*.yaml
```

These forms are defined in the canonical
[`IMPORT.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/docs/IMPORT.md#L1-L30).
Remote URLs make the run dependent on another network service; use an immutable,
authenticated source and consider mounting reviewed files instead.

## A practical repository layout

```text
keycloak/
├── 00-realm.yaml
├── 10-clients.yaml
├── 20-roles.yaml
└── environments/
    ├── development.properties
    └── production.properties
```

Use one realm representation per discovered document unless a tested feature
explicitly supports partial composition. Do not assume that arbitrary Keycloak
exports can be split and merged in any order. Where resources reference one
another, define the dependency first or keep them in one representation.

## Validate before applying

Runtime validation is enabled by default in the shipped
[`application.properties`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/resources/application.properties#L28-L39).
Keep `IMPORT_VALIDATE=true`. For editor assistance, use the version-matched
[`keycloak-config-cli-import-schema.json`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/resources/keycloak-config-cli-import-schema.json).

The schema is a development aid, not proof that Keycloak will accept every
semantic combination. A staging import against the same Keycloak version remains
the strongest pre-production check.

## Cache and checksum behavior

The import cache is enabled by default. If `checksum-with-cache-key=true`, the
cache key scopes checksum state. Give independent pipelines distinct keys when
they own different configuration sets:

```bash
IMPORT_CACHE_KEY=customer-portal-production
IMPORT_BEHAVIORS_CHECKSUM_CHANGED=fail
```

`fail` is useful when a pipeline must not silently replace configuration whose
stored checksum differs. `continue` is the default and reimports changed input.

## Parallel import

`IMPORT_PARALLEL=true` permits parallel processing only where the implementation
supports it. Enable it after a representative test; it does not remove semantic
dependencies between Keycloak resources.

## Upstream model

Keycloak documents how its native realm files are exported and imported in
[Importing and exporting realms](https://www.keycloak.org/server/importExport).
keycloak-config-cli reconciles through the Admin REST API and does not require a
Keycloak restart, so its lifecycle differs from Keycloak startup import.
