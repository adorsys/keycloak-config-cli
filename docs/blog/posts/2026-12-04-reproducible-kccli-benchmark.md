---
date: 2026-12-04
slug: reproducible-kccli-benchmark
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - Configuration as Code
description: >-
  Reproduce a small keycloak-config-cli 6.6.0 benchmark against Keycloak 26.8.1
  with raw results, pinned images, verification, and explicit limitations.
---

# A reproducible kccli benchmark, with limits attached

This benchmark answers one narrow question: how long did one small create and
five unchanged imports take on one local machine? It does not predict production
latency or compare kccli with another tool.

<!-- more -->

## Fixture and environment

The committed [benchmark fixture](https://github.com/adorsys/keycloak-config-cli/tree/b3a331e1b583a752f226966392a008a175e1b877/examples/benchmark)
contains one realm, two realm roles, two groups, and one public client. The run
used:

- `adorsys/keycloak-config-cli:6.6.0-26.8.1` —
  `sha256:1fafe0823820981c5d33d0e7682a27a817f4a178ab6933387a5c2fca366f92f2`;
- `quay.io/keycloak/keycloak:26.8.1` —
  `sha256:3f3c5f8e03c614774b4bd9173b88391fefa4153bfc010d8012d59ad825377332`;
- Docker client 29.9.0 and server 29.9.3;
- Linux x86_64, kernel `7.0.0-43-generic`;
- Keycloak development mode with its container default database; and
- validation and remote state enabled, with parallel import disabled.

No CPU or memory limits were imposed. Other workloads were not controlled.

## Results

| Phase | Run | Wall time (ms) | Exit |
| --- | ---: | ---: | ---: |
| create | 1 | 21,273 | 0 |
| unchanged repeat | 1 | 13,876 | 0 |
| unchanged repeat | 2 | 12,672 | 0 |
| unchanged repeat | 3 | 15,370 | 0 |
| unchanged repeat | 4 | 11,812 | 0 |
| unchanged repeat | 5 | 11,243 | 0 |

The repeat median was 12,672 ms. Container startup for kccli is included in
every measurement; Keycloak startup is excluded. The raw committed CSV is
[`2026-12-04-local.csv`](https://github.com/adorsys/keycloak-config-cli/blob/b3a331e1b583a752f226966392a008a175e1b877/examples/benchmark/results/2026-12-04-local.csv).

After the runs, the script authenticated with Keycloak's `kcadm.sh` and read
the enabled `benchmark` realm. Every import exited zero. The trap then removed
the disposable container, network, and volume.

## Reproduce it

```bash
examples/benchmark/run-benchmark.sh /tmp/results.csv
```

Set `BENCHMARK_RUNS` to change the repeat count. Do not compare two changes on
different machines or with different image digests. Run enough repetitions,
capture server/database telemetry, and publish the full distribution—not only
the fastest result.

## What this does not establish

This fixture has no users, nested groups, authorization policies, identity
providers, large client collections, external database, TLS, ingress, or
concurrent traffic. It does not isolate network time from application startup
or reconciliation. It is a reproducibility seed, not a capacity claim or
service-level objective.

Keycloak documents health and metrics endpoints in
[Health checks](https://www.keycloak.org/observability/health) and
[Metrics](https://www.keycloak.org/observability/configuration-metrics).
Production-oriented tests should collect those signals and database telemetry.

## Evidence

- [Pinned benchmark fixture at the executed commit](https://github.com/adorsys/keycloak-config-cli/tree/b3a331e1b583a752f226966392a008a175e1b877/examples/benchmark)
- [Raw benchmark results at the executed commit](https://github.com/adorsys/keycloak-config-cli/blob/b3a331e1b583a752f226966392a008a175e1b877/examples/benchmark/results/2026-12-04-local.csv)
- [Keycloak health checks](https://www.keycloak.org/observability/health)
- [Keycloak metrics](https://www.keycloak.org/observability/configuration-metrics)

## Related reading

- [Client export performance guidance](../../config/client-export-performance.md)
- [Operations guide](../../guides/operations.md)
- [Benchmark fixture](https://github.com/adorsys/keycloak-config-cli/tree/b3a331e1b583a752f226966392a008a175e1b877/examples/benchmark)

[Run the benchmark fixture](https://github.com/adorsys/keycloak-config-cli/tree/b3a331e1b583a752f226966392a008a175e1b877/examples/benchmark){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="benchmark_fixture" }
[Read Keycloak metrics guidance](https://www.keycloak.org/observability/configuration-metrics){ .md-button data-analytics-event="source_open" data-analytics-label="benchmark_keycloak_metrics" }
