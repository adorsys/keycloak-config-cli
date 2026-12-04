---
date: 2027-06-03
slug: keycloak-organizations-as-code
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Configuration as Code
  - Keycloak 26
description: >-
  Manage Keycloak organizations, domains, members, and identity-provider links
  as reviewed realm configuration with explicit version and ownership checks.
draft: true
---

# Manage Keycloak organizations as code

Organizations add tenant-oriented membership, domains, and identity-provider
associations to a realm. They also add relationships that must be rolled out in
the right order: the realm feature, users, identity providers, organization,
and membership behavior all need compatible server and kccli versions.

<!-- more -->

!!! info "Version gate"

    The project organization guides require Keycloak 26.3.3 or newer and
    keycloak-config-cli 6.5.0 or newer. Recheck the compatibility matrix and
    current tagged release before publication or deployment.

## Start with the upstream model

Keycloak's official
[Managing organizations](https://www.keycloak.org/docs/latest/server_admin/#_managing_organizations)
section explains enabling organizations, domains, members, identity providers,
invitation links, and organization-aware authentication. Read that section
before translating console state into realm configuration.

A minimal project configuration is:

```yaml
realm: partners
enabled: true
organizationsEnabled: true
organizations:
  - name: Acme Corporation
    alias: acme
    enabled: true
    domains:
      - name: acme.example
```

Keep the first import small. Verify that organization support is enabled, the
organization exists, and the domain is exactly the one intended before adding
members or broker links.

## Treat domains as routing and trust configuration

An organization domain is not merely descriptive text. It can participate in
how Keycloak identifies an organization during authentication. Review domain
ownership, uniqueness, case handling, and the login flow in a matching staging
environment.

Do not assign a production email domain from an example. Test both a matching
and non-matching address and confirm which identity provider and organization
context Keycloak selects.

## Define identity providers before linking them

```yaml
identityProviders:
  - alias: acme-oidc
    providerId: oidc
    enabled: true
    config:
      clientId: $(env:ACME_IDP_CLIENT_ID)
      clientSecret: $(file:UTF-8:/run/secrets/acme-idp-client-secret)

organizations:
  - name: Acme Corporation
    alias: acme
    identityProviders:
      - alias: acme-oidc
```

Never commit the upstream client secret. The alias is the stable relationship;
generated IDs from another environment should not be the source of intent.
Keycloak's organization-specific identity-provider behavior is covered in
[Identity providers and organizations](https://www.keycloak.org/docs/latest/server_admin/#_managing_identity_provider_).

## Separate declarative membership from invitation side effects

Member configuration reconciles state. Sending an invitation email is an
external side effect with a recipient, redirect, expiry, SMTP dependency, and
audit requirement. Do not make a normal idempotent import resend invitations.
Use the project's explicit [organization invitation guide](../../organizations/invitations.md)
for that operation and confirm it exists in the tagged release you deploy.

## Roll out one relationship at a time

1. Enable organizations in a disposable or non-production realm.
2. Create one organization and verify its alias and domain.
3. Add an already-tested realm identity provider.
4. Link the provider by alias and exercise a brokered login.
5. Add a synthetic member and verify membership through the Admin API.
6. Repeat the same import and verify no unintended change.
7. Add production domains, providers, and members only after ownership review.

The Keycloak Admin REST API exposes organization resources in the official
[Organizations section](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_organizations).
Use it for post-import assertions instead of relying only on the process exit.

## Evidence

- [Keycloak: Managing organizations](https://www.keycloak.org/docs/latest/server_admin/#_managing_organizations)
- [Keycloak Admin REST API: Organizations](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_organizations)
- [kccli v6.6.0 organization import contract, exact lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/java/de/adorsys/keycloak/config/service/OrganizationImportService.java#L58-L115)
- [Project organization overview](../../organizations/overview.md)
- [Organization configuration guide](../../organizations/configuration.md)

## Related reading

- [Organization identity-provider links](../../organizations/identity-providers.md)
- [Organization members](../../organizations/member-management.md)
- [Organization invitations](../../organizations/invitations.md)

[Open the organization guide](../../organizations/overview.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="organizations_guide" }
[Open Keycloak organization docs](https://www.keycloak.org/docs/latest/server_admin/#_managing_organizations){ .md-button data-analytics-event="source_open" data-analytics-label="organizations_keycloak" }
