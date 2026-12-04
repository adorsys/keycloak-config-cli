---
description: Reuse stable realm configuration across development, staging, and production with injected values.
---

# Manage multiple environments

Keep stable realm structure in version control and inject only the values that
must differ between development, staging, and production.

## One configuration, environment-specific values

```yaml
realm: $(env:REALM_NAME)
enabled: true
clients:
  - clientId: web
    redirectUris: $(env:WEB_REDIRECT_URIS)
    webOrigins: $(env:WEB_ORIGINS)
    secret: $(file:UTF-8:$(env:WEB_CLIENT_SECRET_FILE))
```

Provide arrays as valid JSON, not comma-separated text:

```bash
REALM_NAME=customer-portal
WEB_REDIRECT_URIS='["https://portal.example.com/callback"]'
WEB_ORIGINS='["https://portal.example.com"]'
WEB_CLIENT_SECRET_FILE=/run/secrets/web-client-secret
IMPORT_VARSUBSTITUTION_ENABLED=true
```

The CLI's YAML parser preserves multiline file substitutions, and substituted
strings beginning with `{` or `[` are parsed as objects or arrays. The exact
behavior is documented in the source
[`README.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/README.md#L103-L123).

## Repository pattern

```text
keycloak/
├── realms/
│   ├── customer-portal.yaml
│   └── workforce.yaml
└── environments/
    ├── development.env.example
    ├── staging.env.example
    └── production.env.example
```

Commit example variable names, not secret values. Let the deployment platform
provide secrets and environment-specific URLs.

## Separate ownership with cache keys

When independent pipelines own different realms or domains, use a distinct
`IMPORT_CACHE_KEY` for each ownership boundary. Keep the same key stable across
runs of that boundary.

Do not let two pipelines manage the same resource type in the same realm unless
their deletion and remote-state behavior has been tested together. Configuration
as code needs one clear owner for each managed object.

## Promotion workflow

1. Validate the representation and required variables in pull requests.
2. Import into a disposable or staging Keycloak matching production's version.
3. Review the CLI diff/log and the resulting Admin Console state.
4. Re-run to verify idempotency.
5. Promote the same committed representation; change only injected values.

For the upstream meaning of realm fields, use the version-matched
[Keycloak Admin REST `RealmRepresentation`](https://www.keycloak.org/docs-api/latest/rest-api/index.html#RealmRepresentation).
The CLI's schema helps with structure, but Keycloak remains authoritative for
server-side semantics.
