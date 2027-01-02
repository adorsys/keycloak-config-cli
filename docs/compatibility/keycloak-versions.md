---
description: Exact Keycloak versions exercised by keycloak-config-cli CI and the scope of those compatibility claims.
---

# Tested Keycloak versions

Compatibility claims on this site follow the versions exercised by the current
keycloak-config-cli CI matrix. “Tested” means the project builds and runs its
automated verification against that exact Keycloak version; it does not mean
that every possible extension or realm configuration has been certified.

## Current matrix

| Keycloak version | Compatibility profile used by the build |
| --- | --- |
| `21.1.2` | pre-Keycloak 22 compatibility |
| `22.0.4` | pre-Keycloak 23 compatibility |
| `23.0.7` | pre-Keycloak 26 compatibility |
| `24.0.5` | pre-Keycloak 26 compatibility |
| `25.0.1` | pre-Keycloak 26 compatibility |
| `26.0.5` | pre-Keycloak 26.4 compatibility |
| `26.1.0` | pre-Keycloak 26.4 compatibility |
| `26.5.5` | pre-Keycloak 26.7 compatibility |
| `26.6.2` | pre-Keycloak 26.7 compatibility |
| `26.7.4` | current feature set |
| `26.8.3` | current feature set and default matrix target |

The authoritative list and profile-selection rules are in the source
[`ci.yaml`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/.github/workflows/ci.yaml#L30-L94).
Documentation CI extracts the `KEYCLOAK_VERSION` entries from that file and
fails if this page omits a tested version.

See [Test results per Keycloak version](test-results.md) for the results of the
last CI run, including the tests that were skipped and why.

## Choose an image

For production, use an immutable image tag containing both the
keycloak-config-cli release and the Keycloak version it was built against:

```text
adorsys/keycloak-config-cli:<cli-version>-<keycloak-version>
```

The project also publishes moving aliases, but an immutable tag makes a rollout
reproducible. The exact tag forms are documented in the source
[`README.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/README.md#L291-L305).

## Server-version detection

By default, keycloak-config-cli obtains server information and adapts behavior
where the implementation has version-specific paths. If authentication occurs
against a non-master realm, `/admin/serverinfo` may be forbidden. Set
`keycloak.skip-server-info=true` and provide the exact `keycloak.version` instead.
See [Authenticate outside the master realm](../config/non-master-realm-authentication.md).

## Upgrade procedure

1. Select a CLI build tested with the target Keycloak version.
2. Read both projects' release notes and migration guidance.
3. Import into a staging Keycloak matching the target version.
4. Exercise login, logout, token issuance, identity brokering, and any custom
   extensions used by the realm.
5. Run the identical import a second time and investigate unintended changes.
6. Back up Keycloak according to your platform's recovery procedure before the
   production upgrade.

Use Keycloak's official
[Upgrading Guide](https://www.keycloak.org/docs/latest/upgrading/index.html) for
server migration requirements. Older combinations may work, but absence from
the current matrix means this project is not continuously testing them.
