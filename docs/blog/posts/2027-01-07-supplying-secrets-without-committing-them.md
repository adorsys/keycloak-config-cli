---
date: 2027-01-07
slug: supplying-secrets-without-committing-them
authors:
  - kccli-team
categories:
  - Security
tags:
  - Configuration as Code
  - GitOps
  - Security
description: >-
  Keep Keycloak client secrets and private keys out of Git by mounting secret
  files and resolving them at keycloak-config-cli import time.
draft: true
---

# Supply Keycloak secrets without committing them to Git

Realm configuration belongs in version control; client secrets, passwords, and
private keys do not. keycloak-config-cli can resolve a mounted file when it
imports YAML or JSON, keeping the secret value outside the committed realm
representation.

<!-- more -->

!!! info "Evidence reviewed on December 3, 2026"

    This guide was reviewed against immutable keycloak-config-cli 6.6.0
    documentation and defaults, Keycloak's official import/export guidance,
    and the official Docker Compose and Kubernetes secret documentation. The
    examples are prepared for executable review before publication.

## Commit the reference, not the value

Enable variable substitution and point the sensitive field at a mounted file:

```yaml
realm: customer-portal
enabled: true
clients:
  - clientId: customer-web
    enabled: true
    publicClient: false
    secret: $(file:UTF-8:/run/secrets/customer-web-client-secret)
```

The v6.6.0 README lists both environment and file substitution and documents
the recursive pattern
`$(file:UTF-8:$(env:KEYCLOAK_PASSWORD_FILE))`. See the exact
[v6.6.0 README lines 71–101](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L71-L101).

Variable substitution is disabled by default. Enable it explicitly:

```properties
import.var-substitution.enabled=true
```

The executable v6.6.0 defaults also enable nested substitution and make an
undefined lookup an error. Verify all three values in
[`application.properties` lines 35–39](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L35-L39).

## Docker Compose: grant only the importer access

Docker Compose mounts an explicitly granted secret at
`/run/secrets/<secret_name>`. Its official guidance recommends secrets over
environment variables for passwords and API keys because environment values
can be unintentionally exposed. See
[Docker Compose: Manage secrets securely](https://docs.docker.com/compose/how-tos/use-secrets/).

```yaml
services:
  keycloak-config-cli:
    image: adorsys/keycloak-config-cli:6.6.0-26.8.1
    environment:
      KEYCLOAK_URL: https://keycloak.example.com
      KEYCLOAK_USER: ${KEYCLOAK_USER}
      KEYCLOAK_PASSWORD: ${KEYCLOAK_PASSWORD}
      IMPORT_FILES_LOCATIONS: /config/*
      IMPORT_VARSUBSTITUTION_ENABLED: "true"
    volumes:
      - ./realms:/config:ro
    secrets:
      - customer-web-client-secret

secrets:
  customer-web-client-secret:
    file: ./runtime-secrets/customer-web-client-secret
```

Keep `runtime-secrets/` outside the repository or ignore it and populate it
from the deployment system. The realm directory is mounted read-only. Only the
importer service receives the client secret.

Do not add the secret value to the Compose file, an image layer, or the realm
YAML. The Compose `file` source is a local demonstration boundary, not a secret
manager; production deployments should source the file through their platform's
secret facility.

## Kubernetes: mount a Secret as a volume

A Kubernetes Secret can be exposed to a container as files. The official
documentation states that Secret volume data is made available in the
container filesystem and that a missing non-optional Secret prevents startup.
Read the exact
[Using Secrets as files from a Pod](https://kubernetes.io/docs/concepts/configuration/secret/#using-secrets-as-files-from-a-pod)
section.

```yaml
apiVersion: batch/v1
kind: Job
metadata:
  name: keycloak-config-cli
spec:
  template:
    spec:
      restartPolicy: Never
      containers:
        - name: importer
          image: adorsys/keycloak-config-cli:6.6.0-26.8.1
          env:
            - name: KEYCLOAK_URL
              value: https://keycloak.example.com
            - name: IMPORT_FILES_LOCATIONS
              value: /config/*
            - name: IMPORT_VARSUBSTITUTION_ENABLED
              value: "true"
          volumeMounts:
            - name: realm-config
              mountPath: /config
              readOnly: true
            - name: realm-secrets
              mountPath: /run/secrets
              readOnly: true
      volumes:
        - name: realm-config
          configMap:
            name: customer-portal-realm
        - name: realm-secrets
          secret:
            secretName: customer-portal-realm-secrets
```

Supply Keycloak authentication separately through Secret references or the
workload's approved identity mechanism. The example deliberately omits literal
credentials.

Kubernetes cautions that Secrets are stored unencrypted in etcd by default
unless encryption at rest is configured, and namespace permissions can expose
them. Review the official
[Kubernetes Secret security warning](https://kubernetes.io/docs/concepts/configuration/secret/#information-security-for-secrets)
and apply encryption, least privilege, and namespace isolation appropriate to
your cluster.

## Multiline private keys

For YAML imports, v6.6.0 parses YAML before recursively substituting string
values, preserving multiline file content in a block scalar:

```yaml
components:
  org.keycloak.keys.KeyProvider:
    - name: imported-rsa-key
      providerId: rsa
      config:
        privateKey:
          - |-
            $(file:UTF-8:/run/secrets/example-private-key.pem)
```

The source file controls whether the substituted value has a trailing newline.
The exact behavior and example are in
[v6.6.0 README lines 103–123](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L103-L123).
Create and validate the secret file without unintentionally changing its
content.

## Why not put every secret in an environment placeholder?

keycloak-config-cli supports `$(env:NAME)`, but mounted files reduce the number
of places where a secret becomes a process environment value. Keycloak's own
realm-import documentation warns that environment-variable placeholders have
no variable-name restriction and that sensitive values can be exposed through
placeholder references. Read the exact official section:
[Using environment variables within realm configuration](https://www.keycloak.org/server/importExport#_using_environment_variables_within_the_realm_configuration_files).

This does not make a mounted file automatically safe. Access to the container,
Pod, node, secret store, process logs, or imported Keycloak configuration can
still expose sensitive material. Use platform access controls and avoid logging
resolved configuration.

## Verification gate

Before production, verify all of these without printing the secret:

1. The committed realm file contains only the lookup expression.
2. The secret file is present only at runtime and readable by the importer.
3. The import fails when the required file is absent.
4. The client exists after import and can authenticate with the expected
   secret through a purpose-built test that does not echo credentials.
5. Repository history and generated artifacts do not contain the secret.
6. Rotation is tested by replacing the secret through the platform and
   rerunning the importer.

## Evidence

- [keycloak-config-cli v6.6.0 substitution syntax](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L71-L101)
- [keycloak-config-cli v6.6.0 multiline and security guidance](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L103-L123)
- [keycloak-config-cli v6.6.0 substitution defaults](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L35-L39)
- [Keycloak environment-placeholder warning](https://www.keycloak.org/server/importExport#_using_environment_variables_within_the_realm_configuration_files)
- [Docker Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/)
- [Kubernetes Secrets](https://kubernetes.io/docs/concepts/configuration/secret/)

## Related reading

- [Manage multiple environments](../../guides/multi-environment.md)
- [File substitution operations](../../variable-substitution/file-operations.md)
- [Configuration reference](../../reference/configuration.md)

[Configure file-based substitution](../../guides/multi-environment.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="secrets_file_substitution" }
[Open the pinned v6.6.0 evidence](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L71-L123){ .md-button data-analytics-event="source_open" data-analytics-label="secrets_v660_readme" }
