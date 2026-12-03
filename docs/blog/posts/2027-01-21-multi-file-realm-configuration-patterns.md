---
date: 2027-01-21
slug: multi-file-realm-configuration-patterns
authors: [kccli-team]
categories: [Tutorials]
tags: [Configuration as Code, GitOps]
description: >-
  Split Keycloak realm configuration into reviewable files without assuming
  unsafe merge order, shared ownership, or deletion behavior.
draft: true
---

# Structure multi-file Keycloak realm configuration safely

Small configuration files are easier to own and review, but splitting a realm
does not remove dependencies or deletion boundaries. Use file patterns for
discovery and make ownership explicit.

<!-- more -->

!!! info "Evidence reviewed on December 3, 2026"

    This draft is based on keycloak-config-cli 6.6.0 import-pattern and
    managed-resource documentation. Its examples require executable review
    before publication.

## What the CLI guarantees

`import.files.locations` accepts multiple locations, Spring resource patterns,
remote resources, and ZIP resources. The tagged documentation defines `?`,
`*`, `**`, and `{label:regex}` matching with concrete examples:
[v6.6.0 `IMPORT.md` lines 1–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/IMPORT.md#L1-L30).

That is a discovery contract. It is not evidence that arbitrary realm exports
can be split at any JSON boundary, merged in an assumed filename order, or
owned by competing pipelines.

## Use one explicit ownership boundary

```text
keycloak/
├── customer-portal/
│   ├── realm.yaml
│   ├── clients.yaml
│   └── roles.yaml
└── workforce/
    └── realm.yaml
```

Every imported document should identify its realm:

```yaml
realm: customer-portal
clients:
  - clientId: customer-web
    enabled: true
```

```yaml
realm: customer-portal
roles:
  realm:
    - name: customer-support
```

Discover the reviewed directory with a pinned image:

```bash
docker run --rm \
  -e KEYCLOAK_URL="https://keycloak.example.com" \
  -e KEYCLOAK_USER="${KEYCLOAK_USER}" \
  -e KEYCLOAK_PASSWORD="${KEYCLOAK_PASSWORD}" \
  -e IMPORT_FILES_LOCATIONS='/config/customer-portal/*.yaml' \
  -v "$PWD/keycloak:/config:ro" \
  adorsys/keycloak-config-cli:6.6.0-26.8.1
```

The base container invocation is documented in the
[v6.6.0 README lines 41–53](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L41-L53).

## Do not encode dependencies only in filenames

Names such as `10-clients.yaml` and `20-roles.yaml` help reviewers navigate a
repository, but this article does not claim they establish semantic import
ordering. When one resource depends on another, keep the dependent definition
together or prove the split with the exact release and Keycloak version in a
disposable realm.

Keycloak remains authoritative for realm representation semantics. Use its
[Admin REST `RealmRepresentation`](https://www.keycloak.org/docs-api/latest/rest-api/index.html#RealmRepresentation)
to confirm field meaning, then test the relationship through keycloak-config-cli.

## Protect shared resource families

Splitting files can make omissions harder to see. For resource families also
changed manually or by another controller, start with `no-delete` and keep
remote state enabled:

```properties
import.remote-state.enabled=true
import.managed.group=no-delete
import.managed.role=no-delete
import.managed.client=no-delete
```

The exact v6.6.0 managed modes and remote-state boundary are documented in
[`MANAGED.md` lines 65–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L65-L74).
Do not let two jobs fully manage the same resource family in the same realm.

## Verification gate

1. Parse every YAML or JSON file in CI.
2. Confirm every document names the intended realm.
3. Import the entire pattern into a disposable matching Keycloak version.
4. Verify cross-file references and expected resources.
5. Run the same import again and investigate unintended changes.
6. Remove one test resource and verify the configured deletion policy.
7. Promote the exact reviewed files and pinned image pair.

## Evidence

- [v6.6.0 import patterns](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/IMPORT.md#L1-L30)
- [v6.6.0 managed-resource boundary](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L65-L74)
- [Keycloak Admin REST `RealmRepresentation`](https://www.keycloak.org/docs-api/latest/rest-api/index.html#RealmRepresentation)

## Related reading

- [Discover and import configuration files](../../guides/import-files.md)
- [Managed resources and deletion behavior](../../config/managed-resource.md)
- [Apply configuration from CI/CD](../../use-cases/ci-cd.md)

[Review import-file patterns](../../guides/import-files.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="multi_file_import_patterns" }
[Open the pinned v6.6.0 import contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/IMPORT.md#L1-L30){ .md-button data-analytics-event="source_open" data-analytics-label="multi_file_v660_import" }
