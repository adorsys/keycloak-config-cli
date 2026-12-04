---
title: Terminology and Style Guide
description: Naming and writing standards for factual keycloak-config-cli content.
---

# Terminology and style guide

| Use | Avoid | Reason |
| --- | --- | --- |
| `keycloak-config-cli` or `kccli` after definition | Keycloak Config CLI, KCC | Match the project name and avoid ambiguous abbreviations. |
| Keycloak | keycloak | Product name. |
| realm configuration | realm config when unexplained | Prefer clear prose outside commands. |
| configuration as code | configuration-as-code except as an adjective | Standard grammar. |
| reconcile | sync magically | Describes desired-state behavior without overstating it. |
| tested with | fully compatible with | Testing never proves every extension and realm shape. |
| managed resource | owned resource unless ownership is defined | Match kccli terminology. |
| remote state | state file | The implementation does not expose a user-managed state file. |

Write direct, outcome-oriented titles. Use sentence case for headings. Put the
warning before a destructive command. Prefer exact versions, observable
results, and primary evidence over adjectives such as “easy,” “safe,” “best,”
or “production-ready.” Use “production-ready” only when the article defines
and verifies the relevant production controls.
