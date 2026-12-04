# GitHub Discussion adaptation: What proves an upgrade is compatible?

Publication state: prepared for February 18, 2027 after the website article.

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/compatibility-testing-before-keycloak-upgrade/`

Category: General.

## Draft

“Supports Keycloak 26” is not enough evidence for a production upgrade.

For keycloak-config-cli 6.6.0, the immutable CI matrix names exact Keycloak
versions and compatibility profiles:
[v6.6.0 `ci.yaml` lines 34–113](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/.github/workflows/ci.yaml#L34-L113).
The README defines immutable image tags containing both versions:
[v6.6.0 lines 291–305](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/README.md#L291-L305).

That matrix is a baseline, not certification of every extension and realm. A
credible rehearsal imports the real configuration into the exact target
Keycloak version, repeats the import, exercises the authentication paths the
applications use, and proves backup and rollback.

Read the server-side changes in the official
[Keycloak Upgrading Guide](https://www.keycloak.org/docs/latest/upgrading/index.html).

The clean canonical URL above will be published only after the website article
is live.

What evidence does your team require before approving a Keycloak and
keycloak-config-cli version pair?

## Medium adaptation

After the canonical website article is live and its maintainer review passes,
import the complete article into Medium and configure the clean canonical URL
above. Preserve the exact v6.6.0 CI-matrix and image-tag links, the official
Keycloak Upgrading Guide, and the limitation that the project matrix is not
certification for every extension, realm, database, or topology. Do not claim
compatibility beyond the tested version pair and reproduced application paths.

## LinkedIn

“Supports Keycloak 26” is too broad for a production upgrade decision.

This prepared playbook starts with the immutable keycloak-config-cli 6.6.0 CI
matrix, selects an exact Keycloak target, pins both versions, and then rehearses
the real realm, extensions, repeated import, application authentication paths,
backup, and rollback. The project matrix is a baseline—not certification for
every extension, database, topology, or realm.

It also links directly to the official Keycloak Upgrading Guide. Publish only
after the compatibility review and canonical article are complete:
`https://adorsys.github.io/keycloak-config-cli/blog/compatibility-testing-before-keycloak-upgrade/`

#Keycloak #Upgrade #ConfigurationAsCode

## GitHub publication checklist

- [ ] Maintainer compatibility review is complete.
- [ ] Canonical article is live and linked above.
- [ ] Website link uses the documented GitHub Discussion campaign parameters.
- [ ] Matrix claims were refreshed against current immutable evidence.
- [ ] Publish in the correct Discussion category.
- [ ] Record the Discussion URL in this file and roadmap.
