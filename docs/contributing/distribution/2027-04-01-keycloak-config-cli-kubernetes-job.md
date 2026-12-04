---
description: Distribution copy for the keycloak-config-cli Kubernetes Job article.
---

# Distribution package: keycloak-config-cli Kubernetes Job

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/keycloak-config-cli-kubernetes-job/`

## GitHub Discussion

**Title:** How do you gate a Kubernetes release on kccli state verification?

The new guide uses a finite Job, pinned image pair, scoped service account,
read-only configuration, separate Secret, bounded retry, and post-Job
verification. A completed Job proves process success, not application login.

Which resource or authentication assertion should every production Job run?

## LinkedIn

kccli reconciles configuration and exits, so a Kubernetes Job matches its
lifecycle better than a continuously restarted Deployment. The production
pattern adds a pinned image, service account, read-only config, bounded retry,
serialized ownership, and state verification.

## Slack

Prepared Kubernetes guide: deploy kccli as a finite Job and make its completion
a release gate. Includes Secret caveats, concurrency, retries, and verification.
What failure policy does your cluster use for realm imports?

## Medium note

Import the canonical article with its placeholder and timeout warnings intact.
Set the clean canonical URL above.
