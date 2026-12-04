---
date: 2027-05-20
slug: import-troubleshooting-methodology
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - Configuration as Code
description: >-
  Troubleshoot keycloak-config-cli imports by classifying the failure,
  minimizing the fixture, and verifying the resulting Keycloak state.
draft: true
---

# A repeatable methodology for troubleshooting kccli imports

Changing random settings until an import passes destroys evidence. A better
method separates file discovery, authentication, authorization, transport,
model compatibility, reconciliation, and verification—and changes one
variable at a time.

<!-- more -->

## 1. Freeze the failing inputs

Record:

- exact kccli image tag and digest;
- Keycloak version;
- non-secret command or environment-variable names;
- mounted file names and checksums;
- exit code and exception;
- whether this is the first or a repeated import; and
- the last known successful version pair and input commit.

Do not paste secrets or an unreviewed production export into the record.

## 2. Classify before changing anything

| Symptom | First boundary to test |
| --- | --- |
| “No files found” | Mount path, glob quoting, excludes, hidden-file setting |
| HTTP 401 | Login realm, grant type, client/user credential |
| HTTP 403 | Realm-management roles and server-info permission |
| TLS failure | Truststore, CA chain, hostname, client certificate |
| HTTP 400 | Submitted representation and target Keycloak model |
| Unexpected deletion | Remote state, family mode, empty arrays, competing writers |
| Slow or timed-out run | Resource family, Admin API, server, database, network |
| Exit zero but wrong state | Missing post-import assertions or ownership assumption |

Keycloak's official Admin REST reference identifies the endpoint contracts and
status codes by resource family:
[Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/index.html).

## 3. Prove file discovery

The canonical import settings are documented in
[`IMPORT.md` lines 7–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/IMPORT.md#L7-L30).
Quote globs so the CLI resolves them inside its container:

```bash
-e IMPORT_FILES_LOCATIONS='/config/*.yaml'
```

Inspect the same mounted path from a disposable container. Confirm the file
extension, permissions, exclusions, and whether hidden files are intentionally
included.

## 4. Separate authentication from authorization

An HTTP 401 means the credential was not accepted. An HTTP 403 means a token
was accepted but lacks permission for the requested operation. Do not “fix” a
403 by granting global administrator access without identifying the endpoint
and required realm-management role.

Keycloak documents service-account role assignment in
[Using a service account](https://www.keycloak.org/docs/latest/server_admin/#_service_accounts).
For a non-master login realm, server-info access can be a separate boundary;
use the version-scoped project
[authentication guide](../../guides/authentication.md).

## 5. Minimize the realm representation

Copy the failure into a disposable realm and remove unrelated top-level
families. Replace names, URLs, users, attributes, and secrets with synthetic
values while preserving the failing shape.

After each reduction, run the exact same version pair. A useful minimal fixture
contains the smallest resource and relationship that still produces the same
status code or exception.

Do not replace omission with an empty array casually: the v6.6.0
[managed-resource contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L33-L40)
gives those states different reconciliation meaning.

## 6. Increase logging progressively

Start with `LOGGING_LEVEL_KEYCLOAK_CONFIG_CLI=DEBUG`. Enable HTTP or
realm-config trace only in an isolated environment after synthetic
reproduction fails. The exact v6.6.0 log groups are defined in
[`application.properties` lines 68–71](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L68-L71).

Assume trace output contains tokens, headers, secrets, realm data, or users.
Redact and rotate exposed credentials before sharing anything.

## 7. Verify state independently

After a successful retry, query Keycloak through the Admin API or `kcadm.sh`.
Check exact IDs or names, relationships, redirect URIs, flow bindings, and
which resources must be absent. Then run the same import again.

Keycloak packages `kcadm.sh` with the server distribution and documents its
configuration and commands in the exact
[Admin CLI section](https://www.keycloak.org/docs/latest/server_admin/#admin-cli).

## 8. Write the conclusion as a falsifiable statement

Good:

> With kccli 6.6.0-26.8.1, Keycloak 26.8.1, and the attached two-client
> synthetic fixture, changing the second client's protocol from X to Y changes
> the response from HTTP 400 to success; a repeat import preserves both clients.

Weak:

> Updating the configuration fixed it.

Include what was tested, what changed, the observed response, and the limits of
the conclusion.

## Evidence

- [v6.6.0 import file contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/IMPORT.md#L7-L30)
- [v6.6.0 managed-resource semantics](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L27-L74)
- [v6.6.0 log groups](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L68-L71)
- [Keycloak Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/index.html)
- [Keycloak Admin CLI](https://www.keycloak.org/docs/latest/server_admin/#admin-cli)

## Related reading

- [Troubleshooting reference](../../troubleshooting.md)
- [Authentication guide](../../guides/authentication.md)
- [Safe logging](2027-03-18-safe-http-and-realm-logging.md)

[Open the troubleshooting checklist](../../troubleshooting.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="troubleshooting_method_guide" }
[Open the Keycloak Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/index.html){ .md-button data-analytics-event="source_open" data-analytics-label="troubleshooting_method_api" }
