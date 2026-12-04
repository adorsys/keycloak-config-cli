---
description: Map the supported keycloak-config-cli product surface to maintained guides and primary evidence.
---

# Documentation coverage

This index maps the supported product surface to maintained site documentation
and its primary evidence. It targets keycloak-config-cli source commit
[`7ec47cc6`](https://github.com/adorsys/keycloak-config-cli/tree/7ec47cc6).

| Area | Site documentation | Primary evidence | Status |
| --- | --- | --- | --- |
| Install and first import | [Installation](../installation.md), [Quick start](../quick-start.md) | [README quick start](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/README.md#L41-L69) | Covered |
| All runtime options and defaults | [Configuration reference](configuration.md), [Executable defaults](runtime-defaults.md) | [`application.properties`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/resources/application.properties#L11-L66) and property classes | Covered and source-checked |
| Authentication, service accounts, bearer tokens, signed assertions, TLS | [Authentication](../guides/authentication.md) | [`KeycloakConfigProperties`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/java/de/adorsys/keycloak/config/properties/KeycloakConfigProperties.java#L34-L117) | Covered |
| File patterns, URLs, ZIPs, validation, cache, parallel import | [Import files](../guides/import-files.md) | [`IMPORT.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/docs/IMPORT.md#L1-L30) | Covered |
| Variable and file substitution, arrays, JavaScript | [Variable substitution](../variable-substitution/overview.md) | [README substitution](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/README.md#L71-L188) | Covered |
| Managed deletion, remote state, merge behavior, protected roles | [Managed resources](../config/managed-resource.md), [Configuration reference](configuration.md#state-checksums-and-update-behavior) | [`MANAGED.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/docs/MANAGED.md#L1-L74), [`ImportConfigProperties`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/java/de/adorsys/keycloak/config/properties/ImportConfigProperties.java#L37-L95) | Covered |
| Normalization and migration limitations | [Normalize an export](../guides/normalize-export.md), [Migrate a realm](../use-cases/migrate-existing-realm.md) | [`NORMALIZE.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/docs/NORMALIZE.md#L1-L51) | Covered |
| Docker, Kubernetes Job, Helm hook | [Docker](../docker-helm/docker-usage.md), [Kubernetes](../docker-helm/kubernetes-deployment.md), [Helm](../docker-helm/helm-chart.md) | [Docker README](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/README.md#L291-L355), [chart Job](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/contrib/charts/keycloak-config-cli/templates/job.yaml#L1-L33) | Covered |
| CI/CD and GitOps-triggered reconciliation | [CI/CD](../use-cases/ci-cd.md) | Docker and Job lifecycle above | Covered |
| Multi-environment configuration and secrets | [Multiple environments](../guides/multi-environment.md), [Operations](../guides/operations.md) | [Spring Boot external config](https://docs.spring.io/spring-boot/reference/features/external-config.html) | Covered |
| Logging, readiness, retries, errors | [Operations](../guides/operations.md), [Troubleshooting](../troubleshooting.md) | [Runtime defaults](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/resources/application.properties#L17-L27) | Covered |
| Supported realm resources | [Supported features](../config/supported-features.md) | [`FEATURES.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/docs/FEATURES.md) | Covered |
| Keycloak compatibility and known limitations | [Compatibility](../compatibility/overview.md), [Limitations](../compatibility/limitations.md) | [CI matrix](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/.github/workflows/ci.yaml) | Covered |
| Organizations and version-specific resources | [Organizations](../organizations/overview.md) | Keycloak [Organizations](https://www.keycloak.org/docs/latest/server_admin/#_managing_organizations) | Covered, version-sensitive |
| Fine-grained admin permissions and authorization | [FGAP v2](../config/fine-grained-admin-permissions-v2.md), [Authorization import](../config/authorization-config-import.md) | Keycloak [Fine-grained admin permissions](https://www.keycloak.org/docs/latest/server_admin/#_fine_grained_permissions) | Covered, version-sensitive |

## Accuracy rules

- CLI behavior is sourced from the current executable defaults, property
  classes, tests, or canonical repository documents.
- Keycloak behavior is linked to official Keycloak documentation.
- Examples pin or explicitly request a version pin for production use.
- Known limitations are stated next to the workflow they affect.
- A page should not claim support for a resource merely because it exists in a
  Keycloak export.

## Automated enforcement

Every documentation build fetches the current `main` branch and runs the
repository's `scripts/check_documentation.py` consistency checker.
The build fails when a bound runtime property is absent, an executable default
changes, the tested Keycloak matrix is missing a version, an authoritative
JSON/YAML example cannot be parsed, a documented CLI option is not bound by the
source, or a documentation link is broken. Strict MkDocs validation separately checks generated navigation and
internal structure. Hashes of the canonical feature, import, management,
normalization, server-info, Docker, and Helm sources force a documentation review
when any of those sources change. The workflow can also be started manually from
GitHub Actions.

If the code and this site disagree, open a
[documentation issue](https://github.com/adorsys/keycloak-config-cli/issues/new)
with the CLI version, Keycloak version, and a link to the conflicting page.
