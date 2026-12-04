---
description: Distribution copy for the kccli versus kcadm article.
---

# Distribution package: kccli versus kcadm

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/kccli-vs-kcadm/`

## GitHub Discussion

**Title:** Where do you use kccli, kcadm, or both?

The comparison separates desired-state reconciliation from imperative Admin
CLI operations and shows a combined pattern: apply with kccli, assert critical
state independently with least-privileged `kcadm.sh`.

## LinkedIn

Choose kccli when the pull request should describe resulting realm state.
Choose kcadm when code should describe one admin operation. Test both paths.

## Slack

New neutral comparison: kccli vs kcadm by ownership, idempotency, credentials,
failure handling, and independent verification.

## Medium note

Keep the exact Keycloak Admin CLI references and website canonical URL.
