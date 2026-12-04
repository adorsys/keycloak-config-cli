---
date: 2027-05-06
slug: large-realm-performance
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - Configuration as Code
description: >-
  Measure and reduce keycloak-config-cli import time in large realms without
  guessing at timeouts or making unsupported performance promises.
draft: true
---

# Diagnose keycloak-config-cli performance in large realms

“The import is slow” is not yet a diagnosis. Large realms can spend time
reading existing state, comparing it, calling the Admin API, waiting on the
database, or applying a specific resource family. Measure those phases before
changing timeouts or splitting configuration.

<!-- more -->

## Record a reproducible baseline

For every measurement, record:

- keycloak-config-cli image tag and digest;
- Keycloak version and deployment topology;
- database engine and relevant resource limits;
- counts of clients, roles, groups, users, identity providers, and flows;
- input file sizes and which top-level families are present;
- remote-state, cache, validation, and parallel-import settings;
- wall-clock duration, exit code, and server-side errors; and
- Keycloak and database CPU, memory, connections, and latency during the run.

Do not publish a single duration without this context. It is not transferable
to another realm or environment.

## Distinguish omission from an empty family

If a run does not intend to manage clients, omit the `clients` field rather
than sending `clients: []`. In the kccli management contract, omitting a family
leaves it untouched; an empty family expresses managed empty state and can
request deletion within the active boundary. See the exact
[v6.6.0 explanation, lines 33–40](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L33-L40).

This is a correctness rule first. It can also avoid work associated with a
resource family that the change does not own.

## Isolate the expensive family

Build controlled variants of the same input:

1. realm settings only;
2. realm settings plus roles;
3. add groups;
4. add clients and client scopes;
5. add authorization resources and policies; and
6. add users only if users are intentionally configuration-managed.

Run each variant against a disposable copy of representative state. The first
step that changes duration or server load materially identifies where deeper
profiling should start.

Do not run destructive variants against production. Keep remote state enabled
and use `no-delete` during diagnosis unless deletion behavior is the explicit
subject of the test.

## Understand export and memory boundaries

Keycloak's own offline export guide warns that a single file can run out of
memory with more than 50,000 users and recommends directory export in that
case. Read the exact official section
[Exporting a realm to a file](https://www.keycloak.org/server/importExport#_exporting_a_realm_to_a_file).
That limit describes Keycloak's offline export path, not a universal kccli
threshold, but it illustrates why dataset shape and export strategy matter.

For Admin API activity, correlate the kccli timestamp with Keycloak server and
database telemetry. Keycloak documents general health and metrics endpoints in
[Enabling Keycloak health checks](https://www.keycloak.org/observability/health)
and [Enabling Keycloak metrics](https://www.keycloak.org/observability/configuration-metrics).

## Change one control at a time

Relevant v6.6.0 defaults include:

```properties
import.validate=true
import.parallel=false
import.cache.enabled=true
import.remote-state.enabled=true
```

See
[`application.properties` lines 28–46](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L28-L46).
Changing several controls together makes the result impossible to attribute.

- Keep validation enabled unless the test is specifically about its cost.
- Compare parallel import only on a disposable realm and verify identical state.
- Preserve checksum/cache behavior between comparable runs.
- Never disable remote state merely to obtain a faster number.

## Treat timeout changes as evidence, not a fix

Increasing client, ingress, transaction, or CI timeouts may allow a known-long
operation to finish. It can also hide a regression or extend production load.
Before changing a timeout, identify which layer timed out and capture the
operation that was still active.

The kccli client defaults are versioned in
[`application.properties` lines 17–18](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L17-L18).
Server and database timeouts belong to their own supported configuration; do
not pass arbitrary Quarkus properties without verifying them against the
deployed Keycloak version.

## A useful performance report

Publish median and tail durations from repeated runs, not only the fastest run.
Include the fixture generator or redacted fixture, commands, version digests,
resource counts, environment, and raw result table. State explicitly what the
benchmark does not cover.

## Evidence

- [v6.6.0 managed-family semantics](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L27-L40)
- [v6.6.0 import defaults](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L28-L46)
- [Keycloak large single-file export warning](https://www.keycloak.org/server/importExport#_exporting_a_realm_to_a_file)
- [Keycloak health checks](https://www.keycloak.org/observability/health)
- [Keycloak metrics](https://www.keycloak.org/observability/configuration-metrics)

## Related reading

- [Client export performance](../../config/client-export-performance.md)
- [Operations guide](../../guides/operations.md)
- [Troubleshooting](../../troubleshooting.md)

[Start with the performance guide](../../config/client-export-performance.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="large_realm_performance_guide" }
[Review executable defaults](../../reference/runtime-defaults.md){ .md-button data-analytics-event="article_cta" data-analytics-label="large_realm_defaults" }
