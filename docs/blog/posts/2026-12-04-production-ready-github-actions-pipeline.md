---
date: 2026-12-04
slug: production-ready-github-actions-pipeline
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - CI/CD
  - GitHub Actions
description: >-
  Build a guarded GitHub Actions workflow for Keycloak configuration with
  scoped secrets, serialized imports, explicit validation, and state checks.
---

# A production-ready GitHub Actions pipeline for keycloak-config-cli

A production workflow needs more than a Docker command. It must restrict
permissions, protect credentials, prevent overlapping imports, fail visibly,
and verify the resulting Keycloak state.

<!-- more -->

!!! info "Success and failure paths tested on December 4, 2026"

    The companion harness imported a valid realm twice and verified its client
    and role. It then submitted an unsupported client protocol and required
    the resulting Keycloak HTTP 400 to fail the run. Versions were
    keycloak-config-cli 6.6.0 and Keycloak 26.8.1.

![GitHub Actions deployment gates](../../static/images/blog/github-actions-pipeline.svg)

## The workflow

The complete example is
[`examples/flagship/github-actions-pipeline/apply-keycloak.yml`](https://github.com/adorsys/keycloak-config-cli/blob/codex/complete-editorial-roadmap/examples/flagship/github-actions-pipeline/apply-keycloak.yml).
Its important controls are visible together:

```yaml
permissions:
  contents: read

concurrency:
  group: keycloak-production
  cancel-in-progress: false

jobs:
  apply:
    runs-on: ubuntu-latest
    environment: production
    steps:
      - uses: actions/checkout@v4
      - name: Apply reviewed realm configuration
        env:
          KEYCLOAK_URL: ${{ vars.KEYCLOAK_URL }}
          KEYCLOAK_CLIENTID: keycloak-config-cli
          KEYCLOAK_CLIENTSECRET: ${{ secrets.KEYCLOAK_CONFIG_CLI_SECRET }}
          KEYCLOAK_GRANTTYPE: client_credentials
        run: |
          docker run --rm \
            -e KEYCLOAK_URL \
            -e KEYCLOAK_CLIENTID \
            -e KEYCLOAK_CLIENTSECRET \
            -e KEYCLOAK_GRANTTYPE \
            -e IMPORT_FILES_LOCATIONS='/config/*.yaml' \
            -e IMPORT_VALIDATE=true \
            -e IMPORT_REMOTE_STATE_ENABLED=true \
            -v "$PWD/keycloak:/config:ro" \
            adorsys/keycloak-config-cli:6.6.0-26.8.1
      - name: Verify resulting state
        run: ./test/verify-realm.sh
```

## Protect the deployment boundary

The `production` environment is where repository administrators configure the
target URL, secret, and any required reviewers. GitHub documents deployment
protection and environment secrets in
[Managing environments for deployment](https://docs.github.com/actions/deployment/targeting-different-environments/managing-environments-for-deployment).

Keep the workflow's token at `contents: read`. The workflow talks to Keycloak
with a separate service account; it does not need repository write access.
Grant that Keycloak account only the administration roles needed for the
managed realms. Keycloak describes realm administration and role mappings in
[Dedicated realm admin consoles](https://www.keycloak.org/docs/latest/server_admin/#_per_realm_admin_permissions).

## Do not overlap production imports

The concurrency group serializes the deployment. `cancel-in-progress: false`
lets an active import finish rather than killing it when a later commit
arrives. GitHub's exact concurrency semantics are in
[Control workflow concurrency](https://docs.github.com/actions/using-jobs/using-concurrency).

This controls GitHub Actions runs using the same group. It cannot serialize a
separate deployment system, a maintainer's laptop, or Admin Console changes.
Operational ownership still needs one agreed production path.

## Keep secrets out of arguments and files

The client secret is read from a GitHub environment secret and passed as an
environment variable. It never appears in the realm YAML or the Docker command
as a literal. keycloak-config-cli documents the client-credentials properties
in the pinned [v6.6.0 executable defaults, lines 11–16](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L11-L16).

Also protect logs. Do not enable HTTP body or realm-configuration logging in a
production workflow until you have tested what the selected level exposes.

## Validation is not a dry run

`IMPORT_VALIDATE=true` validates the realm representation before application;
it does not promise that the workflow makes no writes. The workflow therefore
runs on a reviewed deployment event and follows the import with explicit
assertions.

The test harness proves that a server-side rejection reaches the job as a
failure:

```bash
./examples/flagship/github-actions-pipeline/test-pipeline.sh
```

Its invalid fixture declares `deliberately-unsupported-protocol`. Keycloak
returned HTTP 400 `invalid_input`, keycloak-config-cli exited non-zero, and the
harness treated that result as expected. This checks failure propagation; it
does not enumerate every possible partial-failure or network scenario.

## Verify behavior that users depend on

At minimum, query for the exact realm, clients, redirect URIs, roles, groups,
and authentication flows changed by the pull request. For a high-risk release,
exercise a real login or token flow with a non-privileged test identity.
Keycloak's Admin REST operations are indexed in the official
[Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/index.html).

## Production checklist

- [ ] The image tag and Keycloak target are a tested pair.
- [ ] The production environment requires the intended reviewers.
- [ ] The service account has least-privilege realm administration roles.
- [ ] Configuration is mounted read-only.
- [ ] Remote-state and deletion settings are explicit and reviewed.
- [ ] Overlapping deployments share one concurrency boundary.
- [ ] Assertions check the resulting resources or user-facing flow.
- [ ] Alerts identify failed or stuck deployments.
- [ ] The database restore procedure has been tested for destructive changes.

## Evidence

- [Executable flagship validation](../../contributing/validation/2026-12-04-flagship-series.md)
- [keycloak-config-cli v6.6.0 quick start](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L41-L69)
- [Keycloak Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/index.html)
- [GitHub Actions environments](https://docs.github.com/actions/deployment/targeting-different-environments/managing-environments-for-deployment)
- [GitHub Actions concurrency](https://docs.github.com/actions/using-jobs/using-concurrency)

## Related reading

- [CI/CD deployment guide](../../use-cases/ci-cd.md)
- [Authentication guide](../../guides/authentication.md)
- [CI/CD deployment guide](../../use-cases/ci-cd.md)

[Copy the verified workflow](https://github.com/adorsys/keycloak-config-cli/tree/codex/complete-editorial-roadmap/examples/flagship/github-actions-pipeline){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="github_actions_example" }
[Review CI/CD guidance](../../use-cases/ci-cd.md){ .md-button data-analytics-event="article_cta" data-analytics-label="github_actions_guide" }
