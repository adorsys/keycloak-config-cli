# GitHub Discussion adaptation: How do you split realm configuration?

Publication state: prepared for January 21, 2027 after the website article.

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/multi-file-realm-configuration-patterns/`

Category: General.

## Draft

keycloak-config-cli supports multiple locations and Ant-style resource patterns,
including `*`, `**`, and regex path variables. The immutable contract is
[v6.6.0 `IMPORT.md` lines 1–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/IMPORT.md#L1-L30).

The important limit: discovery patterns do not prove arbitrary merge order or
safe shared ownership. We recommend that every document names its realm, one
pipeline owns each managed resource family, and cross-file relationships are
tested against a disposable Keycloak matching production.

For shared or manually managed families, begin with `no-delete` and remote
state enabled. The exact deletion boundary is pinned in
[v6.6.0 `MANAGED.md` lines 65–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L65-L74).

The clean canonical URL above will be published only after the website article
is live.

How do you divide realm configuration without hiding dependencies between
clients, roles, groups, scopes, and flows?

## Medium adaptation

After the canonical website article is live and its maintainer review passes,
import the complete article into Medium and configure the clean canonical URL
above. Preserve the v6.6.0 import-pattern and managed-resource links, the
statement that discovery patterns do not prove arbitrary merge order, and the
single-owner guidance. Do not add ordering or merge guarantees that the pinned
contract does not provide.

## LinkedIn

Splitting a Keycloak realm into several files can improve ownership and review,
but file discovery patterns do not prove arbitrary merge order or safe shared
ownership.

This prepared guide pins the keycloak-config-cli 6.6.0 import-pattern contract,
keeps one owner for each managed resource family, and requires cross-file
relationships to be exercised against a disposable Keycloak matching the
target environment. It makes no ordering guarantee beyond the cited contract.

Publish only after the canonical article and maintainer review are live:
`https://adorsys.github.io/keycloak-config-cli/blog/multi-file-realm-configuration-patterns/`

#Keycloak #GitOps #ConfigurationAsCode

## GitHub publication checklist

- [ ] Maintainer review is complete.
- [ ] Canonical article is live and its URL is inserted above.
- [ ] Website link uses the documented GitHub Discussion campaign parameters.
- [ ] Claims still match the canonical article.
- [ ] Publish in the correct Discussion category.
- [ ] Record the Discussion URL in this file and roadmap.
