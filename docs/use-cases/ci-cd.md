---
title: Apply Keycloak Configuration from CI/CD
description: Reconcile reviewed Keycloak realm configuration from a finite CI/CD job using pinned images, protected credentials, and post-import verification.
---

# Apply configuration from CI/CD

Use a finite pipeline job when a reviewed configuration revision should be
reconciled with Keycloak.

## GitHub Actions example

```yaml
name: Apply Keycloak configuration

on:
  push:
    branches: [main]
    paths: ["keycloak/**"]

permissions:
  contents: read

jobs:
  apply:
    runs-on: ubuntu-latest
    environment: production
    steps:
      - uses: actions/checkout@v4
      - name: Apply reviewed configuration
        env:
          KEYCLOAK_URL: ${{ vars.KEYCLOAK_URL }}
          KEYCLOAK_CLIENTID: keycloak-config-cli
          KEYCLOAK_CLIENTSECRET: ${{ secrets.KEYCLOAK_CONFIG_CLI_SECRET }}
          KEYCLOAK_GRANTTYPE: client_credentials
        run: |
          docker run --rm \
            -e KEYCLOAK_URL \
            -e KEYCLOAK_CLIENTID \
            -e KEYCLOAK_CLIENTSECRET \
            -e KEYCLOAK_GRANTTYPE \
            -e IMPORT_FILES_LOCATIONS=/config/*.yaml \
            -e IMPORT_VALIDATE=true \
            -v "$PWD/keycloak:/config:ro" \
            adorsys/keycloak-config-cli:VERSION-KEYCLOAK_VERSION
```

Replace the placeholder image tag with an immutable CLI/Keycloak-compatible
tag. The documented tag scheme is in the project's
[`README.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/README.md#L291-L305).

## Production controls

- Protect the target environment with review/approval rules.
- Use a service account with only the required realm-management roles.
- Store credentials in the CI secret store and prevent debug echoing.
- Serialize runs targeting the same realm.
- Preserve logs and the exact configuration commit as deployment evidence.
- Test against the same Keycloak version before production.
- Make a non-zero CLI exit fail the deployment.

## GitOps controllers

Argo CD and Flux can apply a Kubernetes `Job` or Helm hook containing the CLI.
The CLI itself does not continuously watch Git or Keycloak. Your controller owns
the trigger; the CLI performs one reconciliation and exits.

For Kubernetes, continue with
[Run as a Kubernetes Job](../docker-helm/kubernetes-deployment.md).
For Keycloak's own import lifecycle, compare
[Importing a realm during startup](https://www.keycloak.org/server/importExport#_importing_a_realm_during_startup).
