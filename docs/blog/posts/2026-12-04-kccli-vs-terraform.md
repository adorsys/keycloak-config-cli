---
date: 2026-12-04
slug: kccli-vs-terraform
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - Configuration as Code
description: >-
  Compare keycloak-config-cli with the official keycloak/keycloak Terraform
  provider by state model, resource coverage, planning, ownership, and upgrades.
---

# keycloak-config-cli versus Terraform: compare state models, not syntax

Both tools can manage Keycloak through the Admin API, but they represent state
differently. kccli reconciles a realm-shaped JSON or YAML document. Terraform
manages provider-defined resources in Terraform state. Choose the ownership
model your team can operate safely.

<!-- more -->

## Compare the contracts

The current official provider is published as
[`keycloak/keycloak`](https://registry.terraform.io/providers/keycloak/keycloak/latest/docs),
and its source repository points users to that Registry documentation in the
[provider README](https://github.com/keycloak/terraform-provider-keycloak#docs).
kccli 6.6.0 defines its realm-export-based desired-state model in
[README lines 26–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L26-L30).

| Question | kccli | Terraform provider |
| --- | --- | --- |
| Review unit | Realm-shaped JSON/YAML | Individual provider resources |
| Stored state | Optional kccli remote-state metadata plus Keycloak | Terraform state plus Keycloak |
| Change preview | Validate and test in a disposable realm; no universal plan claim | Terraform plan under provider schema |
| Existing resources | Reconcile declared families under kccli semantics | Import or declare resources in Terraform state |
| Coverage boundary | kccli/Keycloak representation support | Provider resource and field support |
| Module ecosystem | Files, substitution, deployment tooling | Terraform modules, expressions, lifecycle |

## Prefer kccli when

- an existing reviewed realm export is the most natural source format;
- the team wants one reconciliation job without adopting Terraform state;
- the required feature exists in the Keycloak representation and kccli model;
- environment input can stay explicit through files or substitution; and
- repeat-import and deletion behavior are tested for owned families.

## Prefer Terraform when

- Keycloak resources belong in a wider infrastructure dependency graph;
- plan review and Terraform policy tooling are required;
- the provider exposes every required resource and field;
- the team already operates secure, locked, backed-up Terraform state; and
- resource import and provider-version upgrades fit its lifecycle.

The provider documents its supported Keycloak window in its
[source README](https://github.com/keycloak/terraform-provider-keycloak#supported-versions).
Check that current statement and the selected provider changelog during every
upgrade; do not copy a compatibility range into a permanent internal promise.

## Avoid two writers

Do not let kccli and Terraform both own the same client, role, group, flow, or
identity provider. A successful run from each tool does not prove a stable
combined state. Assign one writer per resource family or explicit resource,
document imports, and add a test that detects drift after both pipelines run.

Terraform state and kccli remote state solve different problems. Neither is a
backup of the Keycloak database. Keycloak's official
[import/export guide](https://www.keycloak.org/server/importExport) documents
what realm exports omit and the consistency requirements for offline export.

## Run a proof before choosing

Use the same small realm slice with both candidates. Test initial creation,
unchanged rerun, one update, one removal, an out-of-band change, a failed
credential, and an upgrade. Record unsupported fields and operator work. The
decision should follow evidence from your actual resource mix, not a generic
feature-count score.

## Evidence

- [Official Keycloak Terraform provider](https://registry.terraform.io/providers/keycloak/keycloak/latest/docs)
- [Provider source and supported-version statement](https://github.com/keycloak/terraform-provider-keycloak#supported-versions)
- [kccli v6.6.0 purpose](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L26-L30)
- [Keycloak import/export limitations](https://www.keycloak.org/server/importExport)

## Related reading

- [From ClickOps to GitOps](2026-12-04-from-clickops-to-gitops.md)
- [Managed-resource reference](../../config/managed-resource.md)
- [Compatibility policy](../../compatibility/overview.md)

[Review the kccli Quick Start](../../quick-start.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="kccli_vs_terraform_quick_start" }
[Open the provider docs](https://registry.terraform.io/providers/keycloak/keycloak/latest/docs){ .md-button data-analytics-event="source_open" data-analytics-label="kccli_vs_terraform_provider" }
