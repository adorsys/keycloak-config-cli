---
description: Operate the finite keycloak-config-cli reconciliation process with safe retries and observable outcomes.
---

# Operate keycloak-config-cli safely

keycloak-config-cli is a finite reconciliation process. A successful run exits;
it is not a server and does not need a Kubernetes Deployment.

## Readiness and retry behavior

When the CLI may start before Keycloak, enable its bounded availability check:

```bash
KEYCLOAK_AVAILABILITYCHECK_ENABLED=true
KEYCLOAK_AVAILABILITYCHECK_TIMEOUT=120s
KEYCLOAK_AVAILABILITYCHECK_RETRYDELAY=2s
```

This waits only for the configured period. Your scheduler can then use the
process exit code to decide whether to retry the whole job. The exact defaults
are implemented in
[`KeycloakAvailabilityCheck`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/java/de/adorsys/keycloak/config/properties/KeycloakConfigProperties.java#L251-L279).

Set `KEYCLOAK_CONNECTTIMEOUT` and `KEYCLOAK_READTIMEOUT` for individual HTTP
operations. These are not replacements for the overall availability timeout.

## Logging

Use `SPRING_PROFILES_ACTIVE=json-log` for machine-readable logs. Useful groups:

```bash
LOGGING_LEVEL_ROOT=info
LOGGING_LEVEL_KEYCLOAKCONFIGCLI=debug
LOGGING_LEVEL_HTTP=info
LOGGING_LEVEL_REALMCONFIG=info
```

Do not enable `realm-config=trace` in a shared production logging system without
review: it can log realm configuration containing sensitive data. HTTP wire
logging can also expose headers or bodies.

## Secrets

Prefer files over literal command-line arguments, which may appear in process
listings and job metadata. Spring config trees map filenames to properties:

```bash
SPRING_CONFIG_IMPORT=configtree:/run/secrets/
```

A file named `/run/secrets/keycloak.password` supplies `keycloak.password`.
Spring Boot's authoritative behavior is documented under
[Using configuration trees](https://docs.spring.io/spring-boot/reference/features/external-config.html#features.external-config.files.configtree).

For realm-file secrets, enable variable substitution and mount the value:

```yaml
clients:
  - clientId: application
    secret: $(file:UTF-8:/run/secrets/application-client-secret)
```

## Exit status and pipeline behavior

Treat any non-zero exit as a failed reconciliation. Preserve the complete log,
but redact credentials before attaching it to an issue. Do not ignore a failed
run and continue a release whose authorization depends on that configuration.

Run the same input twice in staging. The second run is the idempotency check and
should not produce unintended changes.

## Version compatibility

Use an image built for the Keycloak version you operate. The repository's CI
matrix is the evidence for tested combinations; select the matching release tag
rather than assuming every CLI build supports every Keycloak release. Start at
[Keycloak versions](../compatibility/keycloak-versions.md).

When `keycloak.skip-server-info=true`, supply `KEYCLOAK_VERSION` so the CLI can
still make version-sensitive decisions. Keycloak's own upgrade guide is
[Upgrading Keycloak](https://www.keycloak.org/docs/latest/upgrading/index.html).

## Failure triage

1. Confirm the image/JAR and Keycloak versions.
2. Confirm the discovered file list and mounted paths.
3. Confirm the login realm, grant type, and administrative roles.
4. Separate TLS trust failures from authentication failures.
5. Retry with CLI component logging at `debug`.
6. Reduce to one realm and the smallest failing resource.
7. Check [Troubleshooting](../troubleshooting.md) and known limitations.
