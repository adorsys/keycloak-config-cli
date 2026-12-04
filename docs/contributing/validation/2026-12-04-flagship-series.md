---
description: Reproducible validation evidence for the three keycloak-config-cli flagship examples.
---

# Flagship-series validation — December 4, 2026

This record separates executed observations from documentation research. The
commands live under `examples/flagship/` so reviewers can repeat them.

## Version scope

| Component | Version |
| --- | --- |
| keycloak-config-cli | `6.6.0-26.8.1` |
| Keycloak | `26.8.1` |
| Docker Compose | local runner available on December 4, 2026 |

These results apply to the exact pair above. They are not a claim that every
older or future Keycloak version behaves identically.

## ClickOps-to-GitOps example

`examples/flagship/clickops-to-gitops/run-example.sh` started a disposable
Keycloak instance, imported `realm.yaml`, and queried the resulting state with
Keycloak's `kcadm.sh`. The realm, client, realm role, and group were present.
A second identical import also succeeded and the same four assertions passed.

## GitHub Actions pipeline example

`examples/flagship/github-actions-pipeline/test-pipeline.sh` checked three
paths:

1. the valid configuration imported and its client and role were found;
2. a repeated import succeeded and the assertions still passed; and
3. a deliberately unsupported client protocol produced an Admin API HTTP 400,
   which the harness required to be a failure.

The workflow file itself uses client credentials, read-only repository
permissions, a protected GitHub environment, a concurrency group, a pinned
kccli image, a read-only configuration mount, and a post-import verification
step. GitHub-hosted execution still depends on repository environment setup.

## Realm-normalization example

`examples/flagship/realm-normalization/run-normalization.sh` ran the
`NORMALIZE` operation against `before-realm.json`, compared the generated YAML
byte-for-byte with `after-normalization.yaml`, and checked identifier behavior.

Observed behavior matters here: v6.6.0 removed the generated client `id`, but
retained the top-level realm `id`. The human-reviewed `after-review.yaml`
therefore removes that realm ID and empty generated collections. The example
does not claim that normalization eliminates every environment-specific value.

## Primary references

- [Keycloak Admin Console realm configuration](https://www.keycloak.org/docs/latest/server_admin/#configuring-realms)
- [Keycloak import/export behavior](https://www.keycloak.org/server/importExport)
- [Keycloak Admin CLI](https://www.keycloak.org/docs/latest/server_admin/#admin-cli)
- [keycloak-config-cli v6.6.0 quick start](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L41-L69)
- [keycloak-config-cli v6.6.0 normalization contract](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/NORMALIZE.md#L1-L51)
