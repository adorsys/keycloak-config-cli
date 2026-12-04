---
date: 2026-03-12
slug: keycloak-config-cli-v650-released
authors:
  - kccli-team
categories:
  - Releases
  - Security
tags:
  - Release
  - Security
  - Keycloak 26
  - Configuration as Code
description: >-
  keycloak-config-cli 6.5.0 adds Organizations and Workflows support, safer
  HTTP debug logging, remote-state improvements, and import fixes.
---

# keycloak-config-cli v6.5.0 released

keycloak-config-cli 6.5.0 was released on March 12, 2026 with a security fix,
new import capabilities, and correctness and performance fixes.

<!-- more -->

## Security fix

The release sanitizes passwords, tokens, and credentials from HTTP debug logs
when `LOGGING_LEVEL_HTTP=debug` is enabled. Upgrade if that logging mode is used
in an environment where logs may be retained or shared.

## New capabilities

- Import and manage Keycloak Organizations, including identity providers and members.
- Manage Keycloak Workflows.
- Track groups in remote state and configure subgroups as managed resources.
- Configure Standard Token Exchange through client attributes, including refresh-token mode.
- Ignore selected properties during user updates and optionally merge user realm roles and groups.
- Import the user-profile `defaultValue` property with Keycloak 26.4.0 or later.

## JavaScript substitution

Version 6.5.0 adds opt-in JavaScript substitution. The expression requires two
dollar signs and script evaluation must be enabled:

```yaml
sessionTimeout: $${javascript: 2 * 60 * 60}
```

```text
--import.var-substitution.enabled=true
--import.var-substitution.script-evaluation-enabled=true
```

Do not remove the second `$`; `${javascript: ...}` is not the documented
6.5.0 syntax.

## Selected fixes

- Prevent unnecessary authentication-flow recreation when only realm-level properties change.
- Preserve `clientProfiles` and `clientPolicies` across multi-file imports.
- Avoid redundant OTP-policy, state, and checksum updates.
- Clear empty or null composite realm roles correctly.
- Create authorization scopes before resources to avoid binding errors.
- Reduce timeout risk for realms with many groups.

## Evidence

Every item above comes from the immutable release source:

- [Security entry, exact tagged lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.5.0/CHANGELOG.md#L9-L12)
- [Added features, exact tagged lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.5.0/CHANGELOG.md#L14-L24)
- [Fixes, exact tagged lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.5.0/CHANGELOG.md#L26-L40)
- [JavaScript syntax and opt-in setting, exact tagged lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.5.0/README.md#L103-L119)
- [GitHub release v6.5.0](https://github.com/adorsys/keycloak-config-cli/releases/tag/v6.5.0)
- [Keycloak Server Administration Guide: Client Policies](https://www.keycloak.org/docs/latest/server_admin/#_client_policies)

## Upgrade safely

Pin the release and test the same configuration against a non-production
Keycloak environment:

```bash
docker pull adorsys/keycloak-config-cli:6.5.0
```

Review managed-resource behavior before enabling new resource types. Adding a
resource collection to the desired configuration can change which resources
the tool considers managed.

## Related reading

- [Choose between Keycloak startup import and keycloak-config-cli](2026-12-03-keycloak-startup-import-vs-keycloak-config-cli.md)
- [Managed-resource behavior](../../config/managed-resource.md)
- [The focused v6.4.0 release note](2025-02-21-keycloak-config-cli-6-4-0-released.md)

[Read the managed-resource guide](../../config/managed-resource.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="v650_managed_resources" }
[Download v6.5.0](https://github.com/adorsys/keycloak-config-cli/releases/tag/v6.5.0){ .md-button data-analytics-event="release_download" data-analytics-label="v650_github_release" }
