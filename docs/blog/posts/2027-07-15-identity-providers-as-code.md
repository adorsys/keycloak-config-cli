---
date: 2027-07-15
slug: identity-providers-as-code
authors:
  - kccli-team
categories:
  - Security
tags:
  - Configuration as Code
  - Security
description: >-
  Manage Keycloak OIDC or SAML identity providers as code while keeping
  credentials, mapper behavior, first-login flow, and organization links safe.
draft: true
---

# Manage Keycloak identity providers as code

An identity provider connects two trust domains. Its alias, endpoints, client
credential, mappers, first-login flow, and organization associations need one
coherent review. A successful import does not prove that brokered login is safe
or that account linking behaves as intended.

<!-- more -->

## Keep stable intent and runtime secrets separate

```yaml
identityProviders:
  - alias: corporate-oidc
    providerId: oidc
    enabled: true
    trustEmail: false
    firstBrokerLoginFlowAlias: reviewed-first-login
    config:
      clientId: $(env:CORPORATE_IDP_CLIENT_ID)
      clientSecret: $(file:UTF-8:/run/secrets/corporate-idp-client-secret)
      authorizationUrl: https://login.example.com/oauth2/authorize
      tokenUrl: https://login.example.com/oauth2/token
```

Commit the alias and reviewed endpoints. Mount the client secret at runtime.
Do not paste a production secret into YAML, Helm values, a Docker command,
article, issue, or trace log.

Keycloak's authoritative configuration and broker behavior are documented in
[Identity brokering](https://www.keycloak.org/docs/latest/server_admin/#_identity_broker).

## Choose account-linking behavior deliberately

The first broker login flow decides how Keycloak handles a new external
identity, including account creation and linking. A permissive or misunderstood
flow can connect the wrong external identity to an existing local account.

Review the exact upstream
[First login flow](https://www.keycloak.org/docs/latest/server_admin/#_identity_broker_first_login)
and test:

- first login for a new external user;
- login for an existing linked user;
- collision with an existing email or username;
- disabled or removed external user behavior; and
- administrator recovery if the provider is unavailable.

## Treat mappers as security-relevant transformations

Identity-provider mappers can derive usernames, attributes, groups, and roles
from external claims. Verify both a claim that should grant access and a claim
that must not. Do not assume a mapper imported correctly because it appears by
name.

Query the mapper representation through the official Admin REST
[Identity Providers endpoint](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_identity_providers)
and exercise a real brokered login with synthetic identities.

## Organization links add another membership boundary

On compatible Keycloak versions, the same realm identity provider can be
linked to organizations with per-link membership behavior. Define the realm
provider first and reference it by alias. Review the project
[organization identity-provider guide](../../organizations/identity-providers.md)
and Keycloak's
[organization management section](https://www.keycloak.org/docs/latest/server_admin/#_managing_organizations)
before enabling automatic or managed membership.

## Safe rollout

1. Verify provider metadata and TLS from the Keycloak environment.
2. Import the provider disabled, if the target representation supports that plan.
3. Inspect endpoints, issuer, client ID, mappers, and first-login flow.
4. Enable it in non-production and run positive and negative login tests.
5. Verify account links, roles, groups, and organization membership.
6. Repeat the import and tests.
7. Define provider outage and credential-rotation procedures before production.

Identity providers and mappers default to `full` management in kccli 6.6.0.
Review the exact
[defaults at lines 58–59](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L58-L59)
and test deletion with a synthetic provider.

## Evidence

- [Keycloak identity brokering](https://www.keycloak.org/docs/latest/server_admin/#_identity_broker)
- [Keycloak first broker login](https://www.keycloak.org/docs/latest/server_admin/#_identity_broker_first_login)
- [Keycloak Admin REST API: Identity Providers](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_identity_providers)
- [v6.6.0 managed IDP defaults](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L58-L59)

## Related reading

- [First broker login flow](../../config/first-broker-login-flow.md)
- [Organization IDP links](../../organizations/identity-providers.md)
- [Secret-safe substitution](2027-01-07-supplying-secrets-without-committing-them.md)

[Review identity-provider guidance](../../organizations/identity-providers.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="identity_providers_guide" }
[Open Keycloak broker docs](https://www.keycloak.org/docs/latest/server_admin/#_identity_broker){ .md-button data-analytics-event="source_open" data-analytics-label="identity_providers_keycloak" }
