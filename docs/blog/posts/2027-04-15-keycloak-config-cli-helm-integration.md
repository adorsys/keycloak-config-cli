---
date: 2027-04-15
slug: keycloak-config-cli-helm-integration
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - Configuration as Code
description: >-
  Integrate keycloak-config-cli with Helm hooks without hiding image versions,
  credentials, retry behavior, ownership, or failed release state.
draft: true
---

# Integrate keycloak-config-cli with Helm without hiding the lifecycle

The keycloak-config-cli chart runs a Kubernetes Job as a Helm hook. That can
bind realm reconciliation to a release, but only if the team understands hook
ordering, deletion policy, secrets, and what Helm considers success.

<!-- more -->

## Start from the actual chart behavior

In v6.6.0, the chart defaults declare:

```yaml
annotations:
  "helm.sh/hook": "post-install,post-upgrade,post-rollback"
  "helm.sh/hook-delete-policy": "hook-succeeded,before-hook-creation"
  "helm.sh/hook-weight": "5"
```

Read the immutable
[`values.yaml` lines 16–23](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/contrib/charts/keycloak-config-cli/values.yaml#L16-L23).
The hook runs after install, upgrade, and rollback. A successful previous hook
is deleted, and a previous hook with the same name is removed before creation.
Do not infer that failed Jobs disappear automatically.

Helm documents hook readiness, ordering, and deletion behavior in
[Chart hooks](https://helm.sh/docs/topics/charts_hooks/). Hook-created
resources are not managed like ordinary release resources, so retention and
cleanup need explicit review.

## Pin the chart and image independently

Do not rely on the chart's historical default image tag. Set a tested image
pair explicitly:

```yaml
image:
  repository: docker.io/adorsys/keycloak-config-cli
  tag: 6.6.0-26.8.1
  pullPolicy: IfNotPresent
```

Pin the chart version in the release definition and review chart changes before
upgrading. The image tag expresses both the kccli release and the Keycloak
client/model variant.

## Supply a scoped credential

Use an existing Secret instead of committing the secret value in Helm values:

```yaml
env:
  KEYCLOAK_URL: https://keycloak.example.com
  KEYCLOAK_CLIENTID: keycloak-config-cli
  KEYCLOAK_GRANTTYPE: client_credentials
  KEYCLOAK_AVAILABILITYCHECK_ENABLED: "true"
  IMPORT_FILES_LOCATIONS: /config/*
  IMPORT_REMOTE_STATE_ENABLED: "true"

existingSecrets:
  - name: keycloak-config-cli-credentials
    key: client-secret
    envVar: KEYCLOAK_CLIENTSECRET
```

The v6.6.0 Job template maps `existingSecrets` to `secretKeyRef` in
[`job.yaml` lines 58–66](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/contrib/charts/keycloak-config-cli/templates/job.yaml#L58-L66).
Keycloak's exact service-account setup is documented in
[Using a service account](https://www.keycloak.org/docs/latest/server_admin/#_service_accounts).

## Decide where realm files live

The chart supports inline configuration and an existing configuration Secret.
The default Job mounts the selected Secret at `/config`; see
[`job.yaml` lines 71–85](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/contrib/charts/keycloak-config-cli/templates/job.yaml#L71-L85).

Keep ordinary desired state in Git. If the chart renders it into a Secret only
because that is its storage mechanism, do not mistake the Kubernetes resource
kind for proof that the input is confidential. Real credentials belong in a
separate secret system and should be substituted at runtime.

## Treat the hook as a deployment gate

Use Helm's waiting and timeout behavior deliberately:

```bash
helm upgrade --install realm-config \
  oci://ghcr.io/adorsys/charts/keycloak-config-cli \
  --version YOUR_PINNED_CHART_VERSION \
  --values values.yaml \
  --wait \
  --timeout 10m
```

Verify the current chart repository and command in the
[Helm chart guide](../../docker-helm/helm-chart.md); the placeholder above must
be replaced with a real pinned version. Choose the timeout from observed
imports. A timeout increase is not a substitute for diagnosing a stalled
server, network, or large-realm export.

After Helm reports success, query the exact clients, roles, groups, flows, or
providers changed by the release. Hook completion proves that the process
exited successfully, not that every application path works.

## Rollback semantics require care

Because the default hook also runs after rollback, the configuration packaged
with the rolled-back release can be reapplied. That is useful only when realm
configuration and application version are intentionally coupled.

Before relying on rollback:

1. test the chart rollback in non-production;
2. review deletion behavior in the older realm configuration;
3. confirm database rollback requirements for destructive changes; and
4. verify user-facing authentication after the hook.

Keycloak warns that realm exports are incomplete backups in its official
[import/export guide](https://www.keycloak.org/server/importExport). Helm
rollback does not replace a Keycloak database recovery plan.

## Evidence

- [v6.6.0 chart values](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/contrib/charts/keycloak-config-cli/values.yaml#L1-L78)
- [v6.6.0 Job template](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/contrib/charts/keycloak-config-cli/templates/job.yaml#L1-L95)
- [Helm chart hooks](https://helm.sh/docs/topics/charts_hooks/)
- [Keycloak service accounts](https://www.keycloak.org/docs/latest/server_admin/#_service_accounts)

## Related reading

- [Helm chart guide](../../docker-helm/helm-chart.md)
- [Kubernetes deployment guide](../../docker-helm/kubernetes-deployment.md)
- [Safe deletion](2026-12-17-safe-managed-resource-deletion.md)

[Review the chart guide](../../docker-helm/helm-chart.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="helm_integration_guide" }
[Inspect v6.6.0 chart values](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/contrib/charts/keycloak-config-cli/values.yaml#L1-L78){ .md-button data-analytics-event="source_open" data-analytics-label="helm_integration_source" }
