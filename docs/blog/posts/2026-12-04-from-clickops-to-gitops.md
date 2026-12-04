---
date: 2026-12-04
slug: from-clickops-to-gitops
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - Configuration as Code
  - GitOps
description: >-
  Replace unreviewed Keycloak Admin Console changes with a tested, reversible
  Git workflow using keycloak-config-cli 6.6.0 and Keycloak 26.8.1.
---

# From ClickOps to GitOps for Keycloak realms

The Keycloak Admin Console is excellent for learning and investigation. It is
not, by itself, a review history, a repeatable deployment, or an explanation
of why production changed. A GitOps workflow adds those missing controls
without pretending that every console action can be migrated blindly.

<!-- more -->

![Manual changes becoming a reviewed declarative pipeline](../../static/images/blog/from-clickops-to-gitops.png)

!!! info "Executed on December 4, 2026"

    The example in this article was run twice with
    `adorsys/keycloak-config-cli:6.6.0-26.8.1` against
    `quay.io/keycloak/keycloak:26.8.1`. Both runs verified the realm, client,
    role, and group through Keycloak's Admin CLI. Read the
    [validation record](../../contributing/validation/2026-12-04-flagship-series.md).

## What changes—and what does not

Keycloak documents the Admin Console as the place where administrators perform
most administrative tasks, including creating realms. See the exact official
sections [Using the Admin Console](https://www.keycloak.org/docs/latest/server_admin/#using-the-admin-console)
and [Creating a realm](https://www.keycloak.org/docs/latest/server_admin/#creating-a-realm).
The console remains useful for inspection and emergency diagnosis.

The change is one of authority: reviewed files become the normal source of
desired state. Production console edits become exceptions that must be
captured back into Git or deliberately reverted.

![Realm configuration passing through review, import, and verification](../../static/images/blog/gitops-flow.svg)

## Compare the available approaches

| Approach | Good fit | Important boundary |
| --- | --- | --- |
| Admin Console | Learning, inspection, one-off diagnosis | No Git review or repeatable command by itself |
| `kcadm.sh` | Precise imperative automation | You own ordering, retries, and idempotency logic |
| Keycloak startup import | Initial realm seeding | Existing realms are skipped at startup |
| Terraform provider | Managing granular resources in Terraform state | Requires provider schema and state lifecycle |
| keycloak-config-cli | Reconciling realm-shaped YAML or JSON against a running server | Deletion and ownership settings require deliberate review |

These are not interchangeable claims. Keycloak says startup import skips an
existing realm in [Importing a realm during startup](https://www.keycloak.org/server/importExport#_importing_a_realm_during_startup).
It documents `kcadm.sh` as an imperative Admin CLI in the exact
[Admin CLI section](https://www.keycloak.org/docs/latest/server_admin/#admin-cli).
The Terraform provider documents its resource-oriented provider and
authentication model in the
[provider reference](https://registry.terraform.io/providers/keycloak/keycloak/latest/docs).

## Start with one intentionally small realm

The runnable example uses this desired state:

```yaml
realm: customer-portal
enabled: true
displayName: Customer Portal
registrationAllowed: false
loginWithEmailAllowed: true
roles:
  realm:
    - name: customer-support
      description: Support access managed through Git
groups:
  - name: customers
clients:
  - clientId: customer-web
    enabled: true
    publicClient: true
    standardFlowEnabled: true
    redirectUris:
      - https://customer.example.com/callback
    webOrigins:
      - https://customer.example.com
```

The file is
[`examples/flagship/clickops-to-gitops/realm.yaml`](https://github.com/adorsys/keycloak-config-cli/blob/codex/complete-editorial-roadmap/examples/flagship/clickops-to-gitops/realm.yaml).

## Run a pinned import

Use a tested image pair and a read-only configuration mount:

```bash
docker run --rm --network host \
  -e KEYCLOAK_URL=http://localhost:18180 \
  -e KEYCLOAK_USER=admin \
  -e KEYCLOAK_PASSWORD=admin \
  -e IMPORT_FILES_LOCATIONS=/config/realm.yaml \
  -e IMPORT_REMOTE_STATE_ENABLED=true \
  -e IMPORT_VALIDATE=true \
  -v "$PWD/examples/flagship/clickops-to-gitops:/config:ro" \
  adorsys/keycloak-config-cli:6.6.0-26.8.1
```

The environment-variable mapping and container pattern are documented in the
pinned [v6.6.0 quick start, lines 41–69](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L41-L69).
The example password is only for the disposable local server. Use a scoped
service account and your platform's secret store outside local testing.

## Verify the state, not only the exit code

The example logs in with Keycloak's Admin CLI and checks exact resources:

```bash
./examples/flagship/clickops-to-gitops/run-example.sh
```

A deployment is not proven because the container returned zero. Verify the
realm, client, redirect URIs, roles, groups, and whichever authentication paths
matter to users. Then run the same import again. The December 4 test required
both runs to pass the same assertions.

## Migrate in controlled slices

1. Inventory console-owned resources and their human owners.
2. Export or transcribe one low-risk realm area.
3. Remove generated data and secrets from the candidate file.
4. Review deletion boundaries before the first managed run.
5. Apply to a disposable or non-production realm.
6. Verify resource-level and login behavior.
7. Merge, deploy, and watch for later console drift.

Do not use a realm export as a complete backup. Keycloak's exact
[import/export warning](https://www.keycloak.org/server/importExport) says the
format omits operational state such as persisted sessions and revoked tokens,
and consistency is not guaranteed unless nodes are stopped.

## The ownership decision is the hard part

Remote state is enabled by default in v6.6.0 and limits cleanup to resources
previously tracked by keycloak-config-cli. Per-family `no-delete` modes can
further prevent removal. Review the exact pinned contract in
[`MANAGED.md` lines 65–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L65-L74).

GitOps succeeds when the team agrees who may change a resource, how an
emergency console edit returns to Git, and what evidence a deployment must
produce. The YAML is the easy part.

## Evidence

- [Executable flagship validation](../../contributing/validation/2026-12-04-flagship-series.md)
- [Keycloak: Using the Admin Console](https://www.keycloak.org/docs/latest/server_admin/#using-the-admin-console)
- [Keycloak: Admin CLI](https://www.keycloak.org/docs/latest/server_admin/#admin-cli)
- [Keycloak: startup import](https://www.keycloak.org/server/importExport#_importing_a_realm_during_startup)
- [keycloak-config-cli v6.6.0 quick start](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L41-L69)
- [keycloak-config-cli v6.6.0 managed-resource boundary](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L65-L74)

## Related reading

- [CI/CD use case](../../use-cases/ci-cd.md)
- [Managed-resource behavior](../../config/managed-resource.md)
- [Migrate an existing realm](../../use-cases/migrate-existing-realm.md)

[Run the verified example](https://github.com/adorsys/keycloak-config-cli/tree/codex/complete-editorial-roadmap/examples/flagship/clickops-to-gitops){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="clickops_gitops_example" }
[Review managed-resource boundaries](../../config/managed-resource.md){ .md-button data-analytics-event="article_cta" data-analytics-label="clickops_gitops_managed" }
