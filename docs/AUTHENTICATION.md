# Authentication

## Client-secret Basic authentication

When `keycloak.client-secret` is used, provide the original secret exactly as it was configured in Keycloak. Do **not** percent-encode it yourself. keycloak-config-cli applies the form encoding required by [OAuth 2.0 HTTP Basic client authentication](https://www.rfc-editor.org/rfc/rfc6749#section-2.3.1) before creating the Basic credentials.

For example, configure a secret containing a plus sign as:

```text
KEYCLOAK_CLIENTSECRET=abc+def
```

The decoded Basic credentials contain `abc%2Bdef`; pre-encoding the value as `abc%2Bdef` would encode the percent sign again and authenticate with the wrong secret. This behavior applies to client-secret token acquisition and the server-version check. It does not apply when `keycloak.client-assertion-file` is configured, because client assertions override `keycloak.client-secret`.

## Logging in with your own client on Keycloak 26.8.2+

Keycloak 26.8.2 accepts Admin REST API tokens only from clients that have the built-in `kc-admin-api` client scope ([Keycloak upgrading guide](https://www.keycloak.org/docs/latest/upgrading/index.html), "Admin REST API now enforces an audience check"). On upgrade Keycloak assigns it to `admin-cli` and `security-admin-console` only. If `keycloak.client-id` names another client (for example a service-account client with `keycloak.grant-type=client_credentials`), assign `kc-admin-api` to that client as a default client scope, or every Admin API call fails with `HTTP 401 Unauthorized`.

## Service account with limited permissions

A service account of the imported realm does not need `realm-admin`. Use `keycloak.login-realm` to log in to that realm, set [`keycloak.skip-server-info`](SKIP_SERVER_INFO.md) and `keycloak.version`, and assign these roles of the `realm-management` client to the service account:

| Role | Needed for |
| --- | --- |
| `manage-realm` | Every import, because it updates the realm and stores the checksum and remote state. This is enough for realm settings such as `displayName`. |
| `manage-clients` | `clients` |
| `view-clients` | Realm roles, and the default client scopes of the realm |
| `manage-users` | `users` and `groups` |
| `manage-identity-providers` | `identityProviders` and `identityProviderMappers` |

Assign them before the first import: the realm is updated first, so a role that is missing for a later step fails the import after the realm was changed. The log names that step, for example `Keycloak refused access while importing identity-providers of realm 'my-realm'`.

The error shows what is missing. With `HTTP 401 Unauthorized`, Keycloak refuses the token itself; on Keycloak 26.8.2+ check the `kc-admin-api` client scope described above. With `HTTP 403 Forbidden`, the token is accepted, but the service account lacks a role or the file is for another realm.

## Signed JWT client authentication

Set `keycloak.client-assertion-file` to use **Signed JWT** or **Signed JWT - Federated** authentication. The file overrides `keycloak.client-secret`, is read for every authentication request, and is never cached.

For Kubernetes, follow the [Keycloak Admin Guide](https://www.keycloak.org/docs/latest/server_admin/index.html#_identity_broker_kubernetes). Configure:

- a Kubernetes identity provider with alias `kubernetes` and issuer `https://kubernetes.default.svc.cluster.local`;
- a service-account client using **Signed JWT - Federated**, issuer `kubernetes`, and subject `system:serviceaccount:keycloak:keycloak-config-cli`.

Keycloak 26.4 and 26.5 require `--features=client-auth-federated,kubernetes-service-accounts`. Both features are enabled by default from Keycloak 26.6.

Apply this example in the `keycloak` namespace. Add the usual `/config` import volume for your realm files.

```yaml
apiVersion: v1
kind: ServiceAccount
metadata:
  name: keycloak-config-cli
---
apiVersion: batch/v1
kind: Job
metadata:
  name: keycloak-config-cli
spec:
  template:
    spec:
      serviceAccountName: keycloak-config-cli
      restartPolicy: Never
      containers:
        - name: keycloak-config-cli
          image: adorsys/keycloak-config-cli:latest
          env:
            - name: KEYCLOAK_URL
              value: https://keycloak.example.com
            - name: KEYCLOAK_LOGINREALM
              value: kubernetes
            - name: KEYCLOAK_SKIPSERVERINFO
              value: "true"
            - name: KEYCLOAK_GRANTTYPE
              value: client_credentials
            - name: KEYCLOAK_CLIENTID
              value: keycloak-config-cli
            - name: KEYCLOAK_CLIENTASSERTIONFILE
              value: /var/run/secrets/tokens/keycloak
          volumeMounts:
            - name: client-assertion
              mountPath: /var/run/secrets/tokens
              readOnly: true
      volumes:
        - name: client-assertion
          projected:
            sources:
              - serviceAccountToken:
                  path: keycloak
                  audience: https://keycloak.example.com/realms/kubernetes
                  expirationSeconds: 600
```

For ordinary **Signed JWT**, the file source must provide a new assertion with a unique `jti` for every read; a static assertion file is not supported.
