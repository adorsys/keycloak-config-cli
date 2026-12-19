---
title: keycloak-config-cli Guides
description: Follow task-oriented keycloak-config-cli guides from installation and authentication through CI/CD, Kubernetes, safe operations, and troubleshooting.
---

# Guides

Use these paths to move from a first import to a production operating model.

## Start here

1. [Install keycloak-config-cli](installation.md).
2. [Run the quick start](quick-start.md).
3. [Authenticate to Keycloak](guides/authentication.md).
4. [Discover and import files](guides/import-files.md).
5. [Preview an import with dry-run](guides/dry-run.md).
6. Read the [complete configuration reference](reference/configuration.md).

## Build maintainable configuration

- [Variable substitution](variable-substitution/overview.md)
- [Manage multiple environments](guides/multi-environment.md)
- [Managed resources and deletion](config/managed-resource.md)
- [Supported Keycloak resources](config/supported-features.md)
- [Normalize an existing export](guides/normalize-export.md)

## Deploy and operate

- [Docker usage](docker-helm/docker-usage.md)
- [Kubernetes Job and Helm hook](docker-helm/kubernetes-deployment.md)
- [CI/CD reconciliation](use-cases/ci-cd.md)
- [Safe operations, logs, secrets, and retries](guides/operations.md)
- [Troubleshooting](troubleshooting.md)

## Common use cases

- [Migrate an existing realm](use-cases/migrate-existing-realm.md)
- [Work with arrays](config/environmental-variable-substitution-for-json-array.md)
- [Authenticate outside the master realm](config/non-master-realm-authentication.md)
- [Merge user roles and groups](config/user-roles-groups-merge.md)
- [Manage fine-grained admin permissions v2](config/fine-grained-admin-permissions-v2.md)
- [Configure organizations](organizations/overview.md)

For an auditable map of product capabilities to pages and source evidence, see
[Documentation coverage](reference/documentation-coverage.md).
