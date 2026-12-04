---
description: Associate realm identity providers with Keycloak organizations and configure membership behavior.
---

# Organization identity-provider links

keycloak-config-cli can associate an existing realm identity provider with an
organization. On Keycloak 26.8 and newer, it can also reconcile membership
behavior on each individual association.

## Configure a link

Define the realm identity provider first, then reference its alias from the
organization:

```yaml
identityProviders:
  - alias: corporate-idp
    providerId: oidc
    enabled: true
    config:
      clientId: $(env:CORPORATE_IDP_CLIENT_ID)
      clientSecret: $(file:UTF-8:/run/secrets/corporate-idp-client-secret)

organizations:
  - name: Internal employees
    alias: employees
    identityProviders:
      - alias: corporate-idp
        autoMembership: true
        membershipType: MANAGED
```

Do not commit the identity-provider client secret. The example assumes
[variable substitution](../variable-substitution/overview.md) is enabled and the
secret is mounted in the CLI container.

## Per-organization settings

The same realm identity provider can have different behavior in different
organizations:

```yaml
organizations:
  - name: Internal employees
    alias: employees
    identityProviders:
      - alias: corporate-idp
        autoMembership: true
        membershipType: MANAGED
  - name: External partners
    alias: partners
    identityProviders:
      - alias: corporate-idp
        autoMembership: false
        membershipType: UNMANAGED
```

| Field | Values | Behavior |
| --- | --- | --- |
| `alias` | existing realm IDP alias | Selects the identity-provider association. |
| `autoMembership` | `true`, `false`, or omitted | Controls automatic organization membership for this link. |
| `membershipType` | `MANAGED`, `UNMANAGED`, or omitted | Controls how membership established through this link is classified. |

Both settings are optional. Omitting one preserves its current value, and an
alias-only entry preserves the association's current behavior. Keycloak rejects
`autoMembership: false` together with `membershipType: MANAGED`. Only one
organization can claim managed membership for a shared identity provider.

These rules come directly from the canonical
[`FEATURES.md`](https://github.com/adorsys/keycloak-config-cli/blob/7ec47cc6/docs/FEATURES.md#L63-L91)
added with the feature implementation.

## Version behavior

Per-link `autoMembership` and `membershipType` require Keycloak 26.8 or newer.
Against earlier Keycloak versions, the association retains the server-specific
behavior, while these per-link settings are ignored with a warning because the
server does not expose them.

Use an image built for the Keycloak version being operated and review the
[tested compatibility matrix](../compatibility/keycloak-versions.md). Keycloak's
upstream organization behavior is documented in
[Managing organizations](https://www.keycloak.org/docs/latest/server_admin/#_managing_organizations).

## Safe rollout

1. Test the association and login flow in a matching staging environment.
2. Start with an alias-only entry if existing membership behavior must remain
   untouched.
3. Add `autoMembership` and `membershipType` deliberately.
4. Verify membership after both a new brokered login and an existing member's
   login.
5. Apply the same configuration again and confirm no unintended changes.

## Related guides

- [Organization configuration](configuration.md)
- [Organization members](member-management.md)
- [Multiple environments](../guides/multi-environment.md)
