---
date: 2027-07-01
slug: authentication-flows-as-code
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Configuration as Code
  - Security
description: >-
  Manage Keycloak authentication flows and authenticator configuration by
  alias, with safe binding, execution-order, and login-path verification.
draft: true
---

# Manage Keycloak authentication flows as code

Authentication flows are executable security logic. A syntactically valid
realm representation can still lock out administrators, bypass a required
step, or route every user to the wrong identity provider. Treat a flow change
like application code with tests and recovery access.

<!-- more -->

## Model aliases and dependencies

```yaml
realm: flow-example
enabled: true
authenticationFlows:
  - alias: browser-with-idp
    providerId: basic-flow
    topLevel: true
    builtIn: false
    authenticationExecutions:
      - authenticator: identity-provider-redirector
        requirement: ALTERNATIVE
        authenticatorConfig: default-idp
authenticatorConfig:
  - alias: default-idp
    config:
      defaultProvider: corporate-oidc
browserFlow: browser-with-idp
```

The flow references an authenticator configuration alias, which references an
identity-provider alias, and the realm binds the top-level flow as its browser
flow. Review all four relationships together.

Keycloak documents flow types, requirements, executions, and bindings in
[Authentication flows](https://www.keycloak.org/docs/latest/server_admin/#_authentication-flows).

## Do not carry generated IDs between environments

Realm exports may include internal IDs for flows, executions, and authenticator
configuration. The intended configuration should use stable aliases and the
relationships supported by the target version. Compare the reviewed file with
the project's [authenticator configuration guide](../../config/authorization-config-import.md).

Do not delete every unfamiliar field automatically. Normalize, review, and
test the exact output; some provider configuration is necessary even when an
ID is not.

## Understand execution requirements

`REQUIRED`, `ALTERNATIVE`, `CONDITIONAL`, and `DISABLED` are control flow, not
labels. Changing one requirement can alter whether an execution runs, whether
another execution is accepted, and how a subflow is evaluated.

Before review approval, draw the expected paths for:

- a local user with a valid password;
- a user who must perform OTP or another required action;
- a brokered user from each identity provider;
- an invalid or disabled user; and
- an administrator recovery account.

The article does not restate those semantics because Keycloak is authoritative;
use the exact official
[flow requirement section](https://www.keycloak.org/docs/latest/server_admin/#_authentication-flows)
for the deployed version.

## Roll out without locking out administrators

1. Keep a tested recovery session or separate admin path.
2. Import the unbound custom flow first.
3. Inspect its executions and configuration through the Admin API.
4. Bind it only in a non-production realm.
5. Exercise every expected success and failure path.
6. Repeat the import and the tests.
7. Promote the binding with a documented rollback procedure.

Keycloak's Admin REST API exposes flow and execution operations under
[Authentication Management](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_authentication_management).
Use those endpoints for structural assertions and browser automation for actual
login behavior.

## Deletion deserves a separate review

Authentication flows are `full`-managed by default in kccli 6.6.0. See the
exact
[executable default at line 50](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L50).
Omitting an entire family and providing an empty family are different actions.
Test removal of a non-bound synthetic flow before trusting cleanup in a realm
with built-in and custom flows.

## Evidence

- [Keycloak authentication flows](https://www.keycloak.org/docs/latest/server_admin/#_authentication-flows)
- [Keycloak Admin REST API: Authentication Management](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_authentication_management)
- [v6.6.0 managed defaults](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L50-L66)
- [Project authenticator guide](../../config/authorization-config-import.md)

## Related reading

- [First broker login flow](../../config/first-broker-login-flow.md)
- [Operate safely](../../guides/operations.md)
- [Identity providers](2027-07-15-identity-providers-as-code.md)

[Review flow configuration](../../config/authorization-config-import.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="authentication_flows_guide" }
[Open Keycloak flow docs](https://www.keycloak.org/docs/latest/server_admin/#_authentication-flows){ .md-button data-analytics-event="source_open" data-analytics-label="authentication_flows_keycloak" }
