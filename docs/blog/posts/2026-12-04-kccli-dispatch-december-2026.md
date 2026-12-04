---
date: 2026-12-04
slug: kccli-dispatch-december-2026
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - Configuration as Code
description: >-
  December 2026 kccli Dispatch: verified GitOps examples, current compatibility
  evidence, a reproducible benchmark, and concrete documentation work.
---

# kccli Dispatch — December 2026

This month the documentation program moved from advice to executable evidence:
three flagship workflows, a pinned benchmark, strict source/link validation,
and an editorial system that will not publish future drafts without review.

<!-- more -->

## What changed

- [From ClickOps to GitOps](2026-12-04-from-clickops-to-gitops.md) now includes
  a fixture that applies twice and verifies realm, client, role, and group.
- [Production-ready GitHub Actions](2026-12-04-production-ready-github-actions-pipeline.md)
  records success, repeat, and an actual HTTP 400 failure path.
- [Realm normalization](2026-12-04-migrating-realms-with-normalization.md)
  was tested across all eleven Keycloak images in the current project matrix,
  with missing normalization baselines disclosed rather than hidden.
- The [reproducible benchmark](2026-12-04-reproducible-kccli-benchmark.md)
  publishes its raw CSV, fixture, image digests, and limitations.

## One practical pattern

Apply desired state with kccli, then verify critical state through a separate
read path. The [kccli versus kcadm guide](2026-12-04-kccli-vs-kcadm.md) explains
why the tools complement each other: reconciliation and assertions should not
fail for the same hidden reason.

## Compatibility watch

The project currently tests eleven Keycloak image pairs from 21.1.2 through
26.8.1. That matrix is project evidence, not a promise about every extension,
database, topology, or realm. Before upgrading, use the
[Keycloak upgrade playbook](../../guides/keycloak-upgrade-playbook.md) and read
the official [Keycloak Upgrading Guide](https://www.keycloak.org/docs/latest/upgrading/index.html).

## From the community

The first real-user case study is open for a consenting participant. The
[case-study program](../../contributing/case-study-program.md) defines evidence,
privacy, approval, and correction rules. Recruitment is not counted as a
published customer story.

## What needs help

- run the benchmark fixture on a documented production-like topology;
- propose a sanitized real-world case study; or
- review a scheduled feature article against its exact Keycloak version.

## Evidence

- [v6.6.0 tested Keycloak matrix, exact workflow lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/.github/workflows/ci.yaml#L34-L61)
- [Keycloak Upgrading Guide](https://www.keycloak.org/docs/latest/upgrading/index.html)
- [Flagship validation record](../../contributing/validation/2026-12-04-flagship-series.md)

[Open the contribution guide](../../contributing/writing-articles.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="dispatch_contribute" }
[Try the Quick Start](../../quick-start.md){ .md-button data-analytics-event="article_cta" data-analytics-label="dispatch_quick_start" }
