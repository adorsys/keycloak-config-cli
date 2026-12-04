---
description: Run keycloak-config-cli on Kubernetes as a finite Job, Helm hook, or controlled init step.
---

# Run keycloak-config-cli on Kubernetes

Run keycloak-config-cli as a finite `Job`, Helm hook, or controlled init step.
The process reconciles configuration and exits; a continuously running
`Deployment` adds restart loops without adding watch behavior.

## Job with a client secret

```yaml
apiVersion: batch/v1
kind: Job
metadata:
  name: keycloak-config-cli
spec:
  backoffLimit: 1
  template:
    spec:
      restartPolicy: Never
      containers:
        - name: keycloak-config-cli
          image: adorsys/keycloak-config-cli:VERSION-KEYCLOAK_VERSION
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
          volumeMounts:
            - name: config
              mountPath: /config
              readOnly: true
      volumes:
        - name: config
          configMap:
            name: keycloak-realm-config
```

Replace the placeholder image tag with an immutable build matching your
Keycloak version. A ConfigMap is suitable only for non-secret realm data. Mount
secrets separately and reference them with file substitution or a config tree.

The upstream chart uses the same lifecycle: its template is a `batch/v1` Job
with `restartPolicy: Never`, as shown in
[`templates/job.yaml`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/contrib/charts/keycloak-config-cli/templates/job.yaml#L1-L33).

## Helm chart

The chart's default annotations run after install, upgrade, and rollback and
delete successful or superseded hook Jobs. Pin the chart and image versions,
then supply realm configuration and an existing Secret. Review the exact current
values in
[`values.yaml`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/contrib/charts/keycloak-config-cli/values.yaml#L16-L78).

```yaml
image:
  repository: docker.io/adorsys/keycloak-config-cli
  tag: VERSION-KEYCLOAK_VERSION

env:
  KEYCLOAK_URL: https://keycloak.example.com
  KEYCLOAK_CLIENTID: keycloak-config-cli
  KEYCLOAK_GRANTTYPE: client_credentials
  KEYCLOAK_AVAILABILITYCHECK_ENABLED: "true"
  IMPORT_FILES_LOCATIONS: /config/*

existingSecrets:
  - name: keycloak-config-cli-credentials
    key: client-secret
    envVar: KEYCLOAK_CLIENTSECRET

config:
  customer:
    inline:
      realm: customer
      enabled: true
```

## Workload identity with a signed assertion

For clusters configured with Keycloak's Kubernetes identity provider, project a
service-account token and set:

```yaml
env:
  - name: KEYCLOAK_LOGINREALM
    value: kubernetes
  - name: KEYCLOAK_SKIPSERVERINFO
    value: "true"
  - name: KEYCLOAK_VERSION
    value: "26.8.1"
  - name: KEYCLOAK_GRANTTYPE
    value: client_credentials
  - name: KEYCLOAK_CLIENTID
    value: keycloak-config-cli
  - name: KEYCLOAK_CLIENTASSERTIONFILE
    value: /var/run/secrets/tokens/keycloak
```

The projected token needs the audience configured for the Keycloak client. The
complete Keycloak-side procedure and version requirements belong to Keycloak's
[Kubernetes service accounts](https://www.keycloak.org/docs/latest/server_admin/#_identity_broker_kubernetes)
guide.

## Scheduling and retries

- Use a Job for release-triggered changes.
- Use a CronJob only when periodic reconciliation is an explicit requirement;
  prevent overlapping runs.
- Keep `backoffLimit` bounded because an invalid desired state will not heal by
  retrying indefinitely.
- Use the CLI availability check for Keycloak startup timing.
- Treat Job failure as release failure and retain its logs.

Kubernetes documents the controller semantics in
[Jobs](https://kubernetes.io/docs/concepts/workloads/controllers/job/) and
[CronJobs](https://kubernetes.io/docs/concepts/workloads/controllers/cron-jobs/).

## Related guides

- [Authentication](../guides/authentication.md)
- [Operate safely](../guides/operations.md)
- [Apply from CI/CD](../use-cases/ci-cd.md)
- [Configuration reference](../reference/configuration.md)
