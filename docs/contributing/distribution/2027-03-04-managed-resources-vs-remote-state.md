---
description: Distribution copy for the managed resources versus remote state article.
---

# Distribution package: managed resources versus remote state

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/managed-resources-vs-remote-state/`

## GitHub Discussion

**Title:** Which Keycloak resources should kccli be allowed to delete?

Remote state and `import.managed.<resource>` answer different questions. The
first narrows ownership; the second decides whether an absent item in a family
may be deleted. The new guide maps all four combinations and includes the
tested non-retroactive group transition from 6.6.0/26.8.1.

Which family does your team keep on `no-delete`, and what owns the remaining
resources? Canonical article: `https://adorsys.github.io/keycloak-config-cli/blog/managed-resources-vs-remote-state/?utm_source=github&utm_medium=discussion&utm_campaign=operations_series`

## LinkedIn

Remote state is not a synonym for no-delete. One defines the kccli ownership
boundary; the other disables deletion for a resource family. Our new
version-scoped guide maps the combinations and gives a safe promotion test.
Which Keycloak family remains shared with human administrators in your setup?

## Slack

New kccli operations guide: separate remote-state ownership from per-family
deletion modes before adopting an existing realm. Includes exact v6.6.0
defaults and an executed group-deletion transition. Which family should we test
next?

## Medium note

Import the full canonical article, retain the v6.6.0 scope and transition
limitation, and configure the clean canonical URL above.
