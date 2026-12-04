---
date: 2027-03-18
slug: safe-http-and-realm-logging
authors:
  - kccli-team
categories:
  - Security
tags:
  - Security
  - Automation
description: >-
  Diagnose keycloak-config-cli imports without leaking authorization headers,
  client secrets, realm configuration, or user data into shared logs.
draft: true
---

# Debug keycloak-config-cli without leaking HTTP or realm data

Verbose logs can solve an import failure and create a second incident at the
same time. HTTP wire logs may contain credentials or tokens; realm-config trace
logs may contain secrets, identity-provider settings, user attributes, or
other sensitive configuration.

<!-- more -->

!!! warning "Treat trace output as sensitive data"

    Capture it only in an isolated, access-controlled environment. Review and
    redact it before attaching it to an issue or moving it into a shared log
    system.

## Know the log groups

keycloak-config-cli 6.6.0 defines these groups in executable configuration:

```properties
logging.group.http=org.apache.http.wire
logging.group.realm-config=de.adorsys.keycloak.config.provider.KeycloakImportProvider
logging.group.keycloak-config-cli=de.adorsys.keycloak.config.service,...
```

See the exact
[v6.6.0 lines 68–71](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L68-L71).
Spring Boot maps a group level through environment variables such as
`LOGGING_LEVEL_KEYCLOAK_CONFIG_CLI=DEBUG`.

Start with the CLI group. Do not jump directly to HTTP or realm-config trace.

## Use a diagnostic ladder

### 1. Preserve the ordinary failure

Record the version pair, command shape, exit code, exception class, and the
smallest resource that reproduces the problem. Never copy the raw environment
or an unreviewed realm export into an issue.

### 2. Enable CLI debug only

```bash
docker run --rm \
  -e LOGGING_LEVEL_KEYCLOAK_CONFIG_CLI=DEBUG \
  ... \
  adorsys/keycloak-config-cli:6.6.0-26.8.1
```

This exposes import decisions without deliberately enabling full HTTP wire or
realm representation trace.

### 3. Reproduce with synthetic data

Replace hostnames, realm names, client IDs, redirect URIs, identity-provider
metadata, users, keys, and secrets while preserving the failing shape. If the
failure remains, the synthetic fixture is usually better evidence than a
production trace.

### 4. Enable sensitive groups one at a time

Only if the first three steps are insufficient, use a short-lived isolated run:

```bash
LOGGING_LEVEL_HTTP=TRACE
```

or:

```bash
LOGGING_LEVEL_REALM_CONFIG=TRACE
```

Never enable both by habit. Limit retention and access before starting the run.

## What to assume is exposed

Review output as if it may contain:

- `Authorization` headers and access tokens;
- client secrets, passwords, keys, and certificates;
- SMTP and LDAP connection details;
- identity-provider client credentials and metadata;
- redirect URIs, internal hostnames, and network topology;
- user profile attributes or configured users; and
- the complete before/after realm representation.

Do not rely on generic platform redaction. Many systems mask only values that
exactly match registered secrets, not derived tokens, encoded values, JSON
bodies, or multiline certificates.

Keycloak makes the same operational distinction between useful categories and
potentially sensitive output: its official
[Logging guide](https://www.keycloak.org/server/logging) documents configurable
levels, handlers, and categories. kccli and Keycloak are separate processes;
configure and retain their logs independently.

## A safe issue-report package

Include:

1. exact kccli and Keycloak versions;
2. the deployment method and non-secret settings involved;
3. a minimal synthetic configuration;
4. the ordinary exception and exit code;
5. whether the second run differs; and
6. a redacted excerpt containing only the lines needed to show the failure.

Exclude passwords, tokens, secrets, private keys, full production exports, and
unrelated request/response bodies. Rotate any credential that appears in a log,
even if the issue or message was later deleted.

## CI guardrails

- Keep trace-level variables out of the normal deployment workflow.
- Require an explicitly approved diagnostic environment.
- Disable command echo around authentication setup.
- Store diagnostic artifacts separately with short retention.
- Add a final human redaction review before upload.
- Revoke or rotate exposed credentials immediately.

## Evidence

- [v6.6.0 log-group definitions](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L68-L71)
- [Keycloak server logging guide](https://www.keycloak.org/server/logging)
- [Project operations guide](../../guides/operations.md)
- [Troubleshooting guide](../../troubleshooting.md)

## Related reading

- [Supply secrets without committing them](2027-01-07-supplying-secrets-without-committing-them.md)
- [Authentication guide](../../guides/authentication.md)
- [Operations guide](../../guides/operations.md)

[Use the troubleshooting ladder](../../troubleshooting.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="safe_logging_troubleshooting" }
[Inspect the pinned log groups](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L68-L71){ .md-button data-analytics-event="source_open" data-analytics-label="safe_logging_source" }
