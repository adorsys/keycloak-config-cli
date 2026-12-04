---
date: 2025-02-21
slug: keycloak-config-cli-v640-released
authors:
  - kccli-team
categories:
  - Releases
tags:
  - Release
  - Configuration as Code
description: >-
  keycloak-config-cli 6.4.0 adds support for updating a Keycloak user's
  username through declarative configuration.
---

# keycloak-config-cli v6.4.0: Update usernames through configuration

keycloak-config-cli 6.4.0 was released on February 21, 2025. Its documented
addition is support for updating a user's username through the import
configuration.

<!-- more -->

## What changed

The tagged 6.4.0 changelog records this username-update capability as the
release's addition.

The release scope is intentionally narrow. We do not attribute unrelated
Keycloak compatibility, JavaScript substitution, or performance work to this
version because those items are not present in the tagged 6.4.0 changelog.

## Evidence

- [Tagged 6.4.0 changelog, exact release lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.4.0/CHANGELOG.md#L9-L11)
- [Implementation issue #810](https://github.com/adorsys/keycloak-config-cli/issues/810)
- [GitHub release v6.4.0](https://github.com/adorsys/keycloak-config-cli/releases/tag/v6.4.0)
- [Keycloak Admin REST API: Users](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_users)

## Upgrade safely

Pin the release instead of using a moving tag:

```bash
docker pull adorsys/keycloak-config-cli:6.4.0
```

Test username changes in a non-production realm first. A username can be used
by applications and external processes as an identifier, so changing it may
affect integrations outside Keycloak.

## Related reading

- [How username updates behave](../../config/user-username-update.md)
- [What changed in keycloak-config-cli 6.5.0](2026-03-12-keycloak-config-cli-6-5-0-released.md)

[Review username-update behavior](../../config/user-username-update.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="v640_username_update_docs" }
[Download v6.4.0](https://github.com/adorsys/keycloak-config-cli/releases/tag/v6.4.0){ .md-button data-analytics-event="release_download" data-analytics-label="v640_github_release" }
