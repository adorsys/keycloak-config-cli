---
description: Distribution copy for the safe HTTP and realm logging article.
---

# Distribution package: safe HTTP and realm logging

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/safe-http-and-realm-logging/`

## GitHub Discussion

**Title:** What is your safe escalation path for kccli trace logging?

HTTP wire and realm-config trace can expose tokens, secrets, internal URLs,
identity-provider settings, and user data. The new guide starts with ordinary
failure evidence, CLI debug, and a synthetic fixture before either sensitive
trace group is enabled.

What redaction or short-retention control has prevented a debugging trace from
becoming a security incident?

## LinkedIn

Trace logging can solve one import failure and create a credential incident.
Our new kccli diagnostic ladder starts with minimal evidence and synthetic data,
then enables HTTP or realm trace one at a time in isolation. Rotate any exposed
credential even if the log message is later deleted.

## Slack

Security guide prepared: debug kccli imports without immediately enabling HTTP
wire or realm-config trace. It includes exact log groups, a safe escalation
ladder, and an issue-report package. How does your team review diagnostic logs?

## Medium note

Preserve every warning and the exact log-group source link. Configure the clean
canonical URL above and do not add production trace output to the adaptation.
