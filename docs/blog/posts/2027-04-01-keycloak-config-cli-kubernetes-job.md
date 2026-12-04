---
date: 2027-04-01
slug: keycloak-config-cli-kubernetes-job
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Automation
  - Configuration as Code
description: >-
  Run keycloak-config-cli as a finite Kubernetes Job with client credentials,
  read-only configuration, bounded retries, and explicit deployment status.
draft: true
---

# Run keycloak-config-cli as a Kubernetes Job

keycloak-config-cli reconciles configuration and exits. That lifecycle matches
a Kubernetes `Job`; a continuously running `Deployment` adds restart behavior
without turning the CLI into a configuration watcher.

<!-- more -->

## A production-shaped manifest

```yaml
apiVersion: batch/v1
kind: Job
metadata:
  name: keycloak-config-cli-20270401
spec:
  backoffLimit: 1
  template:
    spec:
      restartPolicy: Never
      containers:
        - name: keycloak-config-cli
          image: adorsys/keycloak-config-cli:6.6.0-26.8.1
          env:
            - name: KEYCLOAK_URL
              value: https://keycloak.example.com
            - name: KEYCLOAK_CLIENTID
              value: keycloak-config-cli
            - name: KEYCLOAK_CLIENTSECRET
              valueFrom:
                secretKeyRef:
                  name: keycloak-config-cli-credentials
                  key: client-secret
            - name: KEYCLOAK_GRANTTYPE
              value: client_credentials
            - name: KEYCLOAK_AVAILABILITYCHECK_ENABLED
              value: "true"
            - name: IMPORT_FILES_LOCATIONS
              value: /config/*.yaml
            - name: IMPORT_REMOTE_STATE_ENABLED
              value: "true"
          volumeMounts:
            - name: realm-config
              mountPath: /config
              readOnly: true
      volumes:
        - name: realm-config
          configMap:
            name: keycloak-realm-config
```

The image is pinned to a kccli/Keycloak pair. The configuration mount is
read-only, the secret is separate, and the Job has a bounded retry count.
Kubernetes documents completion, retries, and pod failure handling in the
official [Job controller guide](https://kubernetes.io/docs/concepts/workloads/controllers/job/).

## Keep configuration and credentials separate

A ConfigMap is for non-secret realm data. Do not put client secrets, identity-
provider secrets, SMTP passwords, private keys, or certificates into the
inline realm YAML. Mount them from a Secret and resolve them at runtime when
needed.

Kubernetes warns that Secrets are not encrypted in etcd by default unless the
cluster is configured for encryption at rest. Review the exact
[Kubernetes Secret security guidance](https://kubernetes.io/docs/concepts/configuration/secret/#information-security-for-secrets)
instead of treating the resource name as a complete security control.

## Use a service account in Keycloak

The manifest uses OAuth client credentials rather than a human administrator
password. Grant only the realm-management roles needed for the target realm.
Keycloak documents enabling and assigning service-account roles in
[Using a service account](https://www.keycloak.org/docs/latest/server_admin/#_service_accounts).

The matching kccli property names are visible in the
[v6.6.0 executable defaults, lines 11–16](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L11-L16).

## Make deployment state visible

The release system should wait for the Job and treat failure as deployment
failure:

```bash
kubectl apply -f keycloak-config-cli-job.yaml
kubectl wait --for=condition=complete job/keycloak-config-cli-20270401 --timeout=5m
kubectl logs job/keycloak-config-cli-20270401
```

Choose the timeout from measured imports, not this example value. A successful
Job still needs resource or behavior assertions appropriate to the change.

## Bound retries and concurrency

An invalid realm file will not heal through unlimited retries. Keep
`backoffLimit` small, preserve failure logs, and require a new reviewed change
to rerun a deterministic validation failure.

For scheduled reconciliation, use a CronJob only when periodic application is
intentional. Set a concurrency policy that prevents overlapping imports.
Kubernetes defines those semantics in the official
[CronJob guide](https://kubernetes.io/docs/concepts/workloads/controllers/cron-jobs/#concurrency-policy).

## The project chart follows the same lifecycle

The v6.6.0 Helm template is a `batch/v1` Job with `restartPolicy: Never`. See
the immutable
[`job.yaml` lines 1–34](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/contrib/charts/keycloak-config-cli/templates/job.yaml#L1-L34).
Use the raw manifest when you want direct ownership; use the chart when its
values and hook lifecycle fit your release process.

## Production checklist

- [ ] The kccli image and target Keycloak version are a tested pair.
- [ ] Authentication uses a scoped service account.
- [ ] Realm configuration is read-only and contains no literal secrets.
- [ ] Remote-state and managed-resource modes are explicit.
- [ ] Retries and execution timeout are bounded.
- [ ] Only one writer can import the target ownership scope at a time.
- [ ] Job completion is followed by exact state or behavior checks.
- [ ] Failure logs have safe retention and do not enable sensitive trace groups.

## Evidence

- [v6.6.0 chart Job template](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/contrib/charts/keycloak-config-cli/templates/job.yaml#L1-L95)
- [Kubernetes Jobs](https://kubernetes.io/docs/concepts/workloads/controllers/job/)
- [Kubernetes Secret security](https://kubernetes.io/docs/concepts/configuration/secret/#information-security-for-secrets)
- [Keycloak service accounts](https://www.keycloak.org/docs/latest/server_admin/#_service_accounts)

## Related reading

- [Kubernetes deployment guide](../../docker-helm/kubernetes-deployment.md)
- [Authentication guide](../../guides/authentication.md)
- [Managed resources](../../config/managed-resource.md)

[Copy the Kubernetes pattern](../../docker-helm/kubernetes-deployment.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="kubernetes_job_guide" }
[Inspect the pinned Job template](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/contrib/charts/keycloak-config-cli/templates/job.yaml#L1-L95){ .md-button data-analytics-event="source_open" data-analytics-label="kubernetes_job_source" }
