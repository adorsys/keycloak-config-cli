# Medium adaptation: Validate Keycloak configuration in CI

Publication state: prepared for February 4, 2027 after the canonical article.

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/ci-validation-for-realm-configuration/`

Suggested title: Validate Keycloak Realm Configuration Before Production

Suggested SEO title: Validate Keycloak Realm Configuration in CI

Suggested SEO description: Use a pinned config-cli image and disposable
Keycloak to validate realm configuration, verify resulting state, and catch
unsafe changes in CI.

Suggested topic: Keycloak

## Draft

# Validate Keycloak realm configuration in CI

Parsing YAML is necessary, but it cannot prove that Keycloak will accept every
relationship or that the resulting realm matches application expectations.

Use layered gates: parse files, start a disposable target-version Keycloak,
apply the configuration with a pinned keycloak-config-cli image, verify exact
Admin API state, and repeat the import.

`IMPORT_VALIDATE=true` is enabled by default in v6.6.0, but it is not presented
as a dry-run. See the immutable
[defaults, lines 28–39](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L28-L39).

Pin both versions, for example:

```text
adorsys/keycloak-config-cli:6.6.0-26.8.1
```

The image-tag contract is documented in
[v6.6.0 README lines 291–305](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L291-L305),
and the tagged CI matrix shows which Keycloak versions the project exercised:
[v6.6.0 `ci.yaml` lines 34–113](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/.github/workflows/ci.yaml#L34-L113).

Do not accept process exit alone. Assert redirect URIs, roles, flows, identity
providers, and deletion behavior through the
[Keycloak Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/)
or purpose-built integration tests. Never give untrusted pull requests
production credentials.

The canonical article will provide the complete GitHub Actions shape and the
verification gate.

## Medium publication checklist

- [ ] Maintainer review and executable validation are complete.
- [ ] Canonical website article is live.
- [ ] Canonical URL is configured and verified in page source.
- [ ] Keep the canonical URL clean and add the documented Medium campaign
  parameters only to reader-facing website links.
- [ ] Title, SEO description, and topic are verified.
- [ ] Published Medium URL is recorded in this file and roadmap.
