# Medium adaptation: Supply Keycloak secrets without committing them

Publication state: prepared; publish after the canonical website article is
live on January 7, 2027.

Canonical website URL: `https://adorsys.github.io/keycloak-config-cli/blog/supplying-secrets-without-committing-them/`

Suggested Medium title: Keep Keycloak Secrets Out of Git with config-cli

Suggested SEO title: Keycloak Secrets Without Committing Them to Git

Suggested SEO description: Mount secret files and resolve them during
keycloak-config-cli imports while keeping client secrets, passwords, and
private keys outside Git.

Suggested topic: Keycloak

## Draft

# Keep Keycloak secrets out of Git with keycloak-config-cli

Realm configuration should be reviewable in version control. Client secrets,
passwords, and private keys should not be stored beside it.

keycloak-config-cli 6.6.0 supports file substitution when variable
substitution is explicitly enabled. Commit a lookup expression:

```yaml
realm: customer-portal
clients:
  - clientId: customer-web
    publicClient: false
    secret: $(file:UTF-8:/run/secrets/customer-web-client-secret)
```

Then mount the value at runtime. The immutable source documents file and
environment lookups, including nested lookups:
[v6.6.0 README lines 71–101](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L71-L101).

Enable substitution explicitly:

```properties
import.var-substitution.enabled=true
```

Docker Compose mounts explicitly granted secrets under `/run/secrets`; its
official guidance explains why this avoids some environment-variable exposure:
[Docker Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/).
Kubernetes can likewise expose a Secret as files in a Pod:
[Kubernetes: Using Secrets as files](https://kubernetes.io/docs/concepts/configuration/secret/#using-secrets-as-files-from-a-pod).

For private keys, the CLI's YAML path preserves multiline file content. The
source file controls the trailing newline. See the exact
[v6.6.0 README lines 103–123](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L103-L123).

Mounted files are not magic protection. Container, Pod, node, secret-store,
and Keycloak access still need least privilege. Kubernetes also warns that
Secrets are stored unencrypted in etcd by default unless encryption at rest is
configured:
[official security warning](https://kubernetes.io/docs/concepts/configuration/secret/#information-security-for-secrets).

Keycloak itself warns that environment-variable placeholders can expose
sensitive values because realm-import placeholders are not restricted by
variable name:
[official Keycloak section](https://www.keycloak.org/server/importExport#_using_environment_variables_within_the_realm_configuration_files).

Before production, prove that the committed file contains only the expression,
the import fails without its required secret file, authentication succeeds
without printing the secret, and rotation works through the platform.

The canonical guide will contain complete Compose and Kubernetes examples,
evidence links, and the verification checklist.

## GitHub Discussion

How do you keep Keycloak secret values out of the realm configuration without
hiding the configuration itself?

The keycloak-config-cli 6.6.0 contract supports explicitly enabled variable
substitution and file-backed expressions, including a YAML form that preserves
multiline private-key content. The prepared guide combines that contract with
official Docker Compose and Kubernetes secret-file guidance.

The boundary matters: a mounted file is still readable by principals with
sufficient container, Pod, node, or secret-store access. Kubernetes also warns
that Secrets are stored unencrypted in etcd by default unless encryption at
rest is configured. The guide therefore verifies missing-secret failure,
rotation, least privilege, and log safety rather than calling a file mount a
complete security control.

Publish this discussion only after the security-reviewed canonical guide is
live:
`https://adorsys.github.io/keycloak-config-cli/blog/supplying-secrets-without-committing-them/`

Which secret-delivery boundary do you use for kccli, and how do you test
rotation without exposing the resolved value?

## LinkedIn

Secret substitution is useful only when the secret boundary is explicit.

The prepared keycloak-config-cli guide uses the v6.6.0 file-expression
contract, mounts secret material outside the committed realm configuration,
and verifies failure when the required secret is absent. It also links to the
official Docker Compose and Kubernetes secret-file guidance and preserves
Kubernetes' warning about encryption at rest.

Mounted files do not replace least privilege, rotation, log review, or a
protected secret store. Publish this copy only after the canonical guide passes
maintainer and security review:
`https://adorsys.github.io/keycloak-config-cli/blog/supplying-secrets-without-committing-them/`

#Keycloak #Security #ConfigurationAsCode

## Medium publication checklist

- [ ] Maintainer and security review are complete.
- [ ] Canonical website article is live and resolves successfully.
- [ ] Import the clean adaptation into Medium.
- [ ] Configure the website article as the canonical URL.
- [ ] Keep the canonical URL clean and add the documented Medium campaign
  parameters only to reader-facing website links.
- [ ] Verify the canonical link in the published page source.
- [ ] Verify title, description, and topic.
- [ ] Record the published Medium URL in this file and the roadmap.
