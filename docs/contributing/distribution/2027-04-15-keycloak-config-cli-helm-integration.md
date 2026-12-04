---
description: Distribution copy for the keycloak-config-cli Helm integration article.
---

# Distribution package: keycloak-config-cli Helm integration

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/keycloak-config-cli-helm-integration/`

## GitHub Discussion

**Title:** Should Keycloak realm configuration run on Helm rollback?

The v6.6.0 chart hook runs after install, upgrade, and rollback. Our new guide
explains the exact hook and deletion policies, independent chart/image pinning,
existing Secrets, verification, and why Helm rollback is not a database recovery
plan.

Do you intentionally couple realm configuration rollback to application
rollback? What evidence made that safe?

## LinkedIn

A Helm hook hides nothing: it is still a finite Job with credentials, retries,
ordering, deletion policy, and failure state. The new kccli guide reads the
actual v6.6.0 templates and treats post-hook verification as part of the release.

## Slack

Prepared Helm integration article: exact post-install/upgrade/rollback hook
behavior, pinned chart and image, external Secret, and rollback safety. Does
your release process reapply realm state during rollback?

## Medium note

Keep the chart-version placeholder explicit; do not turn it into an unpinned
install command. Set the clean canonical URL above.
