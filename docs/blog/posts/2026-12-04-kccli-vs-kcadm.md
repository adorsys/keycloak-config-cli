---
date: 2026-12-04
slug: kccli-vs-kcadm
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - Configuration as Code
description: >-
  Choose between keycloak-config-cli and Keycloak's kcadm Admin CLI by desired
  state, imperative operations, ownership, testing, and operational context.
---

# keycloak-config-cli versus kcadm: choose by operating model

Neither tool is a universal replacement for the other. `kcadm.sh` is
Keycloak's imperative Admin CLI. keycloak-config-cli reconciles a reviewed
realm representation through the Admin API. The right choice depends on
whether the job is an operation or a desired-state declaration.

<!-- more -->

## The primary-source distinction

Keycloak documents `kcadm.sh` as a command-line client for creating and
managing realms, users, clients, and other resources in the exact
[Admin CLI section](https://www.keycloak.org/docs/latest/server_admin/#admin-cli).
The immutable kccli 6.6.0 README defines kccli as declarative, idempotent realm
configuration based on Keycloak's realm-export representation in
[lines 26–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L26-L30).

That produces different review units:

| Need | Prefer | Reason |
| --- | --- | --- |
| Query one resource during diagnosis | `kcadm.sh` | Direct imperative read |
| Perform a one-off supported admin operation | `kcadm.sh` | Explicit command and response |
| Reconcile a reviewed realm definition repeatedly | kccli | Desired state and repeat import |
| Manage resource families with deletion boundaries | kccli | Versioned managed-resource semantics |
| Build a custom procedural workflow | `kcadm.sh` or Admin REST client | Caller controls order and branching |
| Verify kccli's result independently | `kcadm.sh` | Different path for state assertions |

## What you own with kcadm

An imperative script owns discovery, ordering, pagination, retries,
already-exists handling, rollback, and the distinction between a missing
resource and a failed request. Keycloak documents authenticated-session
configuration and the default `kcadm.config` behavior under
[Using the Admin CLI](https://www.keycloak.org/docs/latest/server_admin/#using-the-admin-cli).
In CI, decide deliberately whether to use that file or `--no-config`; never
leave reusable credentials in an unintended home directory.

## What you own with kccli

kccli owns reconciliation only within its documented model. You still own file
review, credentials, version selection, runtime writers, backups, verification,
and the deletion boundary. Read the immutable
[v6.6.0 managed-resource contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L1-L74)
before enabling full reconciliation.

## A strong combined pattern

Use kccli to apply the declaration, then use `kcadm.sh` with a read-only or
least-privileged verification identity to assert critical state. The project's
[verified flagship example](https://github.com/adorsys/keycloak-config-cli/tree/feat/documentation/examples/flagship/clickops-to-gitops)
uses exactly that separation. Verification should fail independently when the
realm, client, role, or group is absent.

## Decision rule

Choose kccli when the pull request should describe the resulting realm state.
Choose `kcadm.sh` when the code should describe a specific admin operation.
Combine them when declarative reconciliation benefits from independent
imperative assertions. Do not claim idempotency merely because a shell script
can be rerun; test the second run and every failure path.

## Evidence

- [Keycloak Admin CLI](https://www.keycloak.org/docs/latest/server_admin/#admin-cli)
- [Using the Keycloak Admin CLI](https://www.keycloak.org/docs/latest/server_admin/#using-the-admin-cli)
- [kccli v6.6.0 purpose](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L26-L30)
- [kccli v6.6.0 managed resources](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L1-L74)

## Related reading

- [From ClickOps to GitOps](2026-12-04-from-clickops-to-gitops.md)
- [Managed-resource reference](../../config/managed-resource.md)
- [Operations guide](../../guides/operations.md)

[Start the Quick Start](../../quick-start.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="kccli_vs_kcadm_quick_start" }
[Open Keycloak Admin CLI docs](https://www.keycloak.org/docs/latest/server_admin/#admin-cli){ .md-button data-analytics-event="source_open" data-analytics-label="kccli_vs_kcadm_keycloak" }
