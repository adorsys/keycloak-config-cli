---
date: 2027-02-04
slug: ci-validation-for-realm-configuration
authors: [kccli-team]
categories: [Tutorials]
tags: [Automation, Configuration as Code, GitOps]
description: >-
  Validate Keycloak realm configuration in CI with parsing, pinned images, a
  disposable server, repeated imports, and explicit state checks.
draft: true
---

# Validate Keycloak realm configuration in CI before production

A valid YAML document is not necessarily a valid Keycloak change. A credible
pipeline checks syntax first, then applies the exact configuration to a
disposable Keycloak and verifies the resulting state.

<!-- more -->

!!! warning "There is no dry-run claim here"

    `IMPORT_VALIDATE=true` is an import setting, not evidence of a no-write
    preview. This workflow uses an isolated Keycloak because semantic
    validation can require real Admin API operations.

## Use layered gates

1. Parse every YAML and JSON document.
2. Build or retrieve the version-matched kccli schema as an editor aid.
3. Start a disposable Keycloak matching the target version.
4. Run a pinned keycloak-config-cli image with validation enabled.
5. Verify exact resources through the Admin API or purpose-built tests.
6. Run the same import again and investigate unintended changes.

The v6.6.0 executable default is `import.validate=true`:
[`application.properties` lines 28–39](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L28-L39).
Keep it enabled, but do not confuse it with a standalone offline linter.

## Pin the version pair

Use an immutable tag containing both versions:

```text
adorsys/keycloak-config-cli:6.6.0-26.8.1
```

The tagged README defines the `a.b.c-x.y.z` image format in
[v6.6.0 lines 291–305](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L291-L305).
The project CI matrix shows that v6.6.0 exercised Keycloak 26.8.1 in
[v6.6.0 `ci.yaml` lines 34–63](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/.github/workflows/ci.yaml#L34-L63).

## GitHub Actions shape

```yaml
name: Validate realm configuration

on:
  pull_request:
    paths: ["keycloak/**"]

permissions:
  contents: read

jobs:
  validate:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: Start disposable Keycloak
        run: docker compose -f test/keycloak-compose.yaml up -d --wait
      - name: Import reviewed configuration
        env:
          KEYCLOAK_PASSWORD: ${{ secrets.CI_KEYCLOAK_PASSWORD }}
        run: |
          docker run --rm --network host \
            -e KEYCLOAK_URL=http://localhost:8080 \
            -e KEYCLOAK_USER=admin \
            -e KEYCLOAK_PASSWORD \
            -e IMPORT_VALIDATE=true \
            -e IMPORT_FILES_LOCATIONS='/config/*.yaml' \
            -v "$PWD/keycloak:/config:ro" \
            adorsys/keycloak-config-cli:6.6.0-26.8.1
      - name: Verify resulting realm state
        run: ./test/verify-realm.sh
      - name: Verify repeat import
        run: ./test/reimport-and-verify.sh
```

The repository must supply the Compose file and verification scripts; the
snippet intentionally does not pretend generic assertions can prove every
realm's requirements. Pin third-party Actions to your organization's approved
policy before adopting the example.

## Assert outcomes, not only exit codes

Check the properties your applications depend on: redirect URIs, enabled
flows, role relationships, identity-provider configuration, and deletion
boundaries. Keycloak documents the relevant read operations and
representations in its
[Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/).

Never run pull-request validation against production. Forked or untrusted pull
requests must not receive deployment credentials. Use a disposable server and
non-production secrets scoped only to the validation job.

## Evidence

- [v6.6.0 validation default](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L28-L39)
- [v6.6.0 image tag contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L291-L305)
- [v6.6.0 Keycloak test matrix](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/.github/workflows/ci.yaml#L34-L113)
- [Keycloak Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/)

## Related reading

- [Apply configuration from CI/CD](../../use-cases/ci-cd.md)
- [Tested Keycloak versions](../../compatibility/keycloak-versions.md)
- [Managed resources and deletion behavior](../../config/managed-resource.md)

[Build the CI validation job](../../use-cases/ci-cd.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="ci_validation_pipeline" }
[Inspect the pinned v6.6.0 matrix](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/.github/workflows/ci.yaml#L34-L113){ .md-button data-analytics-event="source_open" data-analytics-label="ci_validation_v660_matrix" }
