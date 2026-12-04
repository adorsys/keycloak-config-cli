---
date: 2027-10-07
slug: token-exchange-as-code
authors:
  - kccli-team
categories:
  - Security
tags:
  - Configuration as Code
  - Security
description: >-
  Configure Keycloak standard or legacy token exchange with explicit clients,
  audiences, scopes, permissions, and negative-path verification.
draft: true
---

# Manage Keycloak token exchange as code

Token exchange lets a client present one token and request another. That is a
trust delegation boundary: enabling the grant is only the first step. The
requested subject, audience, scopes, requester identity, and permissions all
need explicit review and tests.

<!-- more -->

## Identify the exchange model

Keycloak documents standard token exchange and legacy token exchange separately
in its official [Token Exchange guide](https://www.keycloak.org/securing-apps/token-exchange).
Do not combine configuration examples from the two models. Start with the exact
section for the deployed server:

- [Standard token exchange](https://www.keycloak.org/securing-apps/token-exchange#_standard-token-exchange)
- [Legacy token exchange](https://www.keycloak.org/securing-apps/token-exchange#_legacy-token-exchange)

The client attributes, permissions, supported token directions, and request
parameters differ.

## Keep client credentials out of realm files

Define the client behavior and relationship in Git, but inject client secrets
from the deployment secret store. A simplified client definition might include
service-account and grant-related attributes, but the exact attribute names
must come from the target Keycloak version and project guide:
[Client token exchange](../../config/client-token-exchange.md).

Do not copy both `standard.token.exchange.*` and legacy
`oauth2.token.exchange.*` attributes into one file merely because both appear
in historical examples. Choose and test one model.

## Design the authorization matrix

Before implementation, write expected results for:

| Requester | Subject token | Requested audience | Expected |
| --- | --- | --- | --- |
| approved backend | valid user token | approved API | allow |
| unapproved client | valid user token | approved API | deny |
| approved backend | expired token | approved API | deny |
| approved backend | valid token | unrelated API | deny |
| approved backend | valid token | broader scope | deny or narrow |

This matrix becomes the executable acceptance test. A single successful curl
request cannot establish least privilege.

## Verify token contents and server state

For every allowed exchange, inspect:

- issuer and signature validation;
- subject and authorized party;
- audience;
- granted scopes and roles;
- lifetime and refresh-token behavior; and
- any delegation or actor claim required by the selected model.

For every denied exchange, verify the request fails for the intended reason and
does not issue a usable token. Keycloak's standard request fields and examples
are in the exact
[Standard token exchange request](https://www.keycloak.org/securing-apps/token-exchange#_standard-token-exchange-request)
section.

## Test upgrades before changing the model

Token exchange behavior has evolved across Keycloak releases. Run the full
authorization matrix against the current and target versions before an upgrade.
Do not assume that a deprecated legacy configuration silently becomes standard
token exchange.

## Evidence

- [Keycloak Token Exchange guide](https://www.keycloak.org/securing-apps/token-exchange)
- [Keycloak standard exchange enablement](https://www.keycloak.org/securing-apps/token-exchange#_standard-token-exchange-enable)
- [Keycloak legacy token exchange](https://www.keycloak.org/securing-apps/token-exchange#_legacy-token-exchange)
- [kccli v6.6.0 standard token-exchange fixture, exact lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/test/resources/import-files/clients/27_update_realm__enable_standard_token_exchange.json#L1-L13)
- [Project token-exchange guide](../../config/client-token-exchange.md)

## Related reading

- [Authentication guide](../../guides/authentication.md)
- [Client policies](2027-08-05-client-policies-as-code.md)
- [Compatibility testing](2027-02-18-compatibility-testing-before-keycloak-upgrade.md)

[Review project token-exchange guidance](../../config/client-token-exchange.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="token_exchange_guide" }
[Open Keycloak token-exchange docs](https://www.keycloak.org/securing-apps/token-exchange){ .md-button data-analytics-event="source_open" data-analytics-label="token_exchange_keycloak" }
