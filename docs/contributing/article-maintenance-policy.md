---
title: Article Maintenance Policy
description: Update, warning, replacement, and retirement rules for keycloak-config-cli content.
---

# Article maintenance policy

Review an article when its pinned kccli release, tested Keycloak version,
referenced API, security guidance, or linked source changes.

## Outcomes

- **Still correct:** retain the version-scoped claim and record the review date.
- **Correct for older versions:** add a visible version banner and link to newer
  guidance without rewriting historical evidence.
- **Unsafe or materially wrong:** add a warning immediately and remove the page
  from active distribution until repaired.
- **Superseded:** add a canonical replacement link and retain the old URL for
  inbound links.
- **No longer supportable:** publish a retirement notice explaining why; do not
  silently delete a page that may guide production operations.

Substantive changes update `date.updated`, repeat technical review, and trigger
distribution only when the change materially affects readers. Security fixes
are not held for the normal calendar.

The monthly health audit checks links, source drift, supported-version claims,
warnings, and pages whose last evidence review is more than six months old.
