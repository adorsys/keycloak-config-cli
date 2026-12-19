---
description: Review the keycloak-config-cli runtime defaults that documentation CI compares with the application source.
---

# Executable runtime defaults

This is a reviewable snapshot of the defaults shipped in the current
keycloak-config-cli `application.properties`. Documentation CI compares this
block byte-for-byte with `main`; a source change fails the build until this page
and the explanatory configuration guide are reviewed together.

An empty value means the application does not provide a concrete default.

<!-- source-defaults:start -->
```properties
keycloak.version=@keycloak.version@
normalize.version=@keycloak.version@
keycloak.login-realm=master
keycloak.user=admin
keycloak.client-secret=
keycloak.grant-type=password
keycloak.client-id=admin-cli
keycloak.ssl-verify=true
keycloak.connect-timeout=10s
keycloak.read-timeout=10s
keycloak.availability-check.enabled=false
keycloak.availability-check.timeout=120s
keycloak.availability-check.retry-delay=2s
import.validate=true
import.parallel=false
import.dry-run=false
import.files.excludes=""
import.files.include-hidden-files=false
import.files.code-point-limit=104857600
import.cache.enabled=true
import.cache.key=default
import.var-substitution.enabled=false
import.var-substitution.nested=true
import.var-substitution.undefined-is-error=true
import.var-substitution.prefix=$(
import.var-substitution.suffix=)
import.remote-state.enabled=true
import.remote-state.encryption-salt=2B521C795FBE2F2425DB150CD3700BA9
import.behaviors.remove-default-role-from-user=false
import.behaviors.skip-attributes-for-federated-user=false
import.behaviors.sync-user-federation=false
import.behaviors.checksum-with-cache-key=true
import.behaviors.checksum-changed=continue
import.users.merge-roles=false
import.users.merge-groups=false
import.managed.authentication-flow=full
import.managed.group=full
import.managed.required-action=full
import.managed.client-scope=no-delete
import.managed.scope-mapping=no-delete
import.managed.client-scope-mapping=full
import.managed.component=full
import.managed.sub-component=full
import.managed.identity-provider=full
import.managed.identity-provider-mapper=full
import.managed.role=full
import.managed.client=full
import.managed.client-authorization-resources=full
import.managed.client-authorization-policies=full
import.managed.client-authorization-scopes=full
import.managed.message-bundles=full
import.managed.workflow=full
```
<!-- source-defaults:end -->

Source:
[`application.properties`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/resources/application.properties#L8-L66).

For properties without a value in this file, and for the meaning and safety
implications of each setting, use the [Configuration reference](configuration.md).
