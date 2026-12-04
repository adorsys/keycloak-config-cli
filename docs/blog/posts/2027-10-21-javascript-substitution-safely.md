---
date: 2027-10-21
slug: javascript-substitution-safely
authors:
  - kccli-team
categories:
  - Security
tags:
  - Automation
  - Configuration as Code
  - Security
description: >-
  Use keycloak-config-cli JavaScript substitution as an explicit, sandboxed,
  opt-in transform without hiding secrets or deployment logic.
draft: true
---

# Use JavaScript substitution without hiding configuration intent

JavaScript substitution can compute booleans, numbers, arrays, or objects before
a realm file is parsed. That power also makes the file harder to review and
reproduce. Use it only when ordinary environment or file substitution cannot
express the required value clearly.

<!-- more -->

## Use the supported syntax and both opt-ins

In keycloak-config-cli 6.6.0, the recommended form is:

```json
{
  "realm": "$${javascript: 'customer-' + env.APP_ENV.toLowerCase()}",
  "enabled": "$${javascript: env.APP_ENV !== 'maintenance'}"
}
```

Enable both variable substitution and script evaluation:

```properties
import.var-substitution.enabled=true
import.var-substitution.script-evaluation-enabled=true
```

The exact contract and syntax are documented in the immutable
[v6.6.0 JavaScript guide, lines 1–35](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/javascript-substitution.md#L1-L35).
Do not use the older `$(script:javascript:...)` form in new configuration.

## Keep the expression deterministic

A reviewer should be able to determine the output from the file and declared
inputs. Prefer simple lookup, concatenation, comparison, and small data-shape
construction. Avoid current time, random values, large loops, or environment
enumeration.

The v6.6.0 evaluator exposes a restricted `env` context and documents no host or
network access in
[lines 80–106](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/javascript-substitution.md#L80-L106).
Treat that sandbox as defense in depth, not permission to execute unreviewed
expressions from an untrusted pull request.

## Do not compute secrets into logs or diffs

Use file or environment substitution for secret values. JavaScript should not
concatenate, encode, print, or transform secrets merely to bypass a platform's
secret mechanism. Derived values may no longer match log redaction patterns.

Keep `undefined-is-error=true`, the v6.6.0 default, so a missing production
input fails instead of silently choosing an unsafe value. See
[`application.properties` lines 35–39](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L35-L39).

## Test the rendered types

The double-dollar syntax can return non-string JSON types. Verify the rendered
document before applying it:

- boolean remains boolean, not the string `"true"`;
- number remains numeric;
- array has the intended element types and order;
- object contains no unexpected keys; and
- absent input fails rather than generating a default you did not approve.

Run the same fixture with representative development, staging, and production
inputs. Commit expected redacted outputs or assertions, not secret-bearing
rendered files.

## Prefer a simpler alternative when possible

Use:

- `$(env:NAME)` for a direct environment string;
- `$(file:UTF-8:/path)` for mounted secret content;
- multiple reviewed files for structurally different environments; or
- deployment templating outside kccli when it already owns that concern.

JavaScript is justified when its result is clearer and safer than those
alternatives, not merely shorter.

## Evidence

- [v6.6.0 JavaScript substitution guide](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/javascript-substitution.md#L1-L138)
- [v6.6.0 substitution defaults](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L35-L39)
- [Keycloak Admin REST API: RealmRepresentation](https://www.keycloak.org/docs-api/latest/rest-api/index.html#RealmRepresentation)
- [Project JavaScript guide](../../variable-substitution/javascript-substitution.md)
- [Variable substitution overview](../../variable-substitution/overview.md)

## Related reading

- [Secret-safe substitution](2027-01-07-supplying-secrets-without-committing-them.md)
- [Multiple environments](../../guides/multi-environment.md)
- [Safe logging](2027-03-18-safe-http-and-realm-logging.md)

[Review JavaScript substitution](../../variable-substitution/javascript-substitution.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="javascript_substitution_guide" }
[Open the pinned contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/javascript-substitution.md#L1-L138){ .md-button data-analytics-event="source_open" data-analytics-label="javascript_substitution_source" }
