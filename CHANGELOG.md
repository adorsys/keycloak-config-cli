# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed
- **Possibly breaking:** With `import.managed.identity-provider=full` / `import.managed.identity-provider-mapper=full` (the defaults), identity providers and mappers beyond the first 100 that are missing from the import are now deleted like all others, so an import file listing only some identity providers can remove many more than before; previously they were silently left untouched [#1800](https://github.com/adorsys/keycloak-config-cli/issues/1800)
- **Possibly breaking:** On builds for Keycloak 26.0 to 26.3, organizations beyond the first 10 that are missing from the import are now deleted like all others with `import.managed.organization=full` (the default), so an import file listing only some organizations can remove many more than before. Keycloak also deletes the managed members of a deleted organization. Until now these organizations were silently left untouched, and updating one of them failed because the import tried to create it again. Before upgrading, run the import with `--dry-run` to list the planned deletions (by organization id), or set `import.managed.organization=no-delete` to keep organizations that are missing from the import [#1938](https://github.com/adorsys/keycloak-config-cli/issues/1938)
- With `import.managed.organization=full`, organizations missing from the import are now deleted after all declared organizations were imported instead of before, so an import that fails on a declared organization no longer deletes any organization. As a result, a declared organization can no longer take over the name or domain of an omitted organization in the same import: Keycloak refuses it, the import fails and the omitted organization is kept. Delete the old organization first in that case [#1938](https://github.com/adorsys/keycloak-config-cli/issues/1938)
- Organization import errors now fail the import with a non-zero exit code. Until now they were only logged as warnings and the run exited 0, so a Kubernetes Job reported success for a partly applied configuration. The import now fails when Keycloak refuses to create, update or delete an organization (for example a domain that another organization already uses), to add or remove a member, or to link or unlink an identity provider (for example an alias that does not exist), when a declared member user does not exist, and when an organization has no alias or the same alias is declared twice. Adding a member who already belongs to the organization, or linking an identity provider that is already linked, is still accepted [#1802](https://github.com/adorsys/keycloak-config-cli/issues/1802)

### Added
- Offer a slim JAR without GraalJS alongside the standard JAR. Both support ordinary variable substitution [discussion #1901](https://github.com/adorsys/keycloak-config-cli/discussions/1901).
- Preview the creates, updates and deletes planned by a realm import with `--dry-run` [#1645](https://github.com/adorsys/keycloak-config-cli/issues/1645)
- Support for Keycloak 26.8.3 (default version, CI matrix, normalization baselines). The 26.8.3 master realm export is the same as on 26.8.2 apart from `keycloakVersion`.
- Support for Keycloak 26.8.2 (default version, CI matrix, normalization baselines). Keycloak 26.8.2 adds the built-in `kc-admin-api` client scope (default on `admin-cli` and `security-admin-console`) and the `default-roles` client registration policy to new realms, so the 26.8.2 baselines carry them. Keycloak 26.8.2 also requires the `kc-admin-api` client scope on every client used to log in to the Admin API; see [Logging in with your own client on Keycloak 26.8.2+](docs/AUTHENTICATION.md#logging-in-with-your-own-client-on-keycloak-2682).
- Import per-organization identity-provider link settings (`autoMembership` and `membershipType`) on Keycloak 26.8+, preserving alias-only imports and independently reconciling a shared identity provider for each organization [#1729](https://github.com/adorsys/keycloak-config-cli/issues/1729)

### Fixed
- Organization imports list the organizations of the realm once instead of up to twice for each declared organization [#1938](https://github.com/adorsys/keycloak-config-cli/issues/1938)
- Keep the Netty libraries used by MockServer out of the executable JAR [#1903](https://github.com/adorsys/keycloak-config-cli/issues/1903).
- `import.managed.organization=full` no longer deletes an omitted organization that has pending or expired invitations. Keycloak deletes an organization's invitations with it, so the import removed invitations despite the documented rule that ordinary imports never delete them. The import now fails before deleting anything and names those organizations; add them to the import or delete their invitations first. Omitted organizations without invitations are still removed [#1730](https://github.com/adorsys/keycloak-config-cli/issues/1730)
- Two `ORGANIZATION_INVITATIONS` jobs for the same organization no longer send the same invitation twice when they share a lock directory (`ORGANIZATION_LOCK_DIRECTORY`, default under the Java temporary directory). Keycloak sends the email before it rejects the duplicate with 409, so overlapping jobs sent two emails and one job exited 1 [#1730](https://github.com/adorsys/keycloak-config-cli/issues/1730)
- The `ORGANIZATION_INVITATIONS` operation now checks every email address and client in the file before it sends any invitation. Before, a batch with an unknown client or a malformed address in a later entry exited 1 after Keycloak had already stored and emailed the earlier invitations [#1730](https://github.com/adorsys/keycloak-config-cli/issues/1730)
- A YAML substitution that returns JSON text, for example `jwks.string: '$(env:EXAMPLE_JWKS)'` with `EXAMPLE_JWKS='{"keys":[]}'`, can be kept as text again with the new `!string` tag: `jwks.string: !string '$(env:EXAMPLE_JWKS)'`. Since 6.6.0, a substituted YAML value that starts with `{` or `[` is read as an object or array, so string fields such as `jwks.string` failed with `Cannot deserialize value of type java.lang.String from Object value`; that error now points to `!string`. Untagged substitutions still become lists and objects, for example for `redirectUris`. Regression in 6.6.0 [#1870](https://github.com/adorsys/keycloak-config-cli/issues/1870)
- Importing a realm whose `clients` include the system-managed `admin-permissions` client (FGAP V2) no longer fails on Keycloak 26.8.2 with `Cannot update client 'admin-permissions' ... HTTP 403 Forbidden`. The authentication flow binding overrides step now skips that client like the client import itself does; Keycloak 26.8.2 answers 403 instead of 400 to its update. When FGAP V2 cannot be detected (for example with `keycloak.skip-server-info=true`), a 403 on that client is skipped with a warning, as for `realm-management`. A realm import with `adminPermissionsEnabled: true` marks that client as system-managed even when FGAP V2 cannot be detected, so it is neither updated nor deleted. A client is taken for `admin-permissions` by its `name` only when it has no `clientId`.
- When Keycloak refuses with 403 to assign or remove a user's `realm-management` roles, the import now fails with an error that names the user, the roles and Keycloak's rule, instead of a bare `HTTP 403 Forbidden`. In a realm with `adminPermissionsEnabled: true`, only a server admin or an account with `realm-admin` can map these roles. The FGAP V2 section in `docs/FEATURES.md` explains it [#1803](https://github.com/adorsys/keycloak-config-cli/issues/1803)
- Recreating a top-level authentication flow that is bound as the realm's `firstBrokerLoginFlow` (Keycloak 24+) no longer fails with `Cannot remove authentication flow, it is currently in use`. The realm binding is moved to the temporary flow while the flow is recreated and set back afterwards, like the browser and other realm flow bindings. Before a flow is recreated, every authenticator in it and its sub-flows is checked against the providers Keycloak offers, so an unknown authenticator fails the import and leaves the existing flow unchanged instead of half recreated. If recreating a flow fails after it was deleted, for example on an invalid requirement or a missing authenticator config definition, the previous flow with its sub-flows and authenticator configs is restored before the realm, identity provider and client bindings are set back [#1747](https://github.com/adorsys/keycloak-config-cli/issues/1747)
- With the default protected-role settings, a realm role named `admin` or `create-realm` in an application realm is updated, deleted and has its composites synced again like any other role. Until now these names were protected in every realm, so the composites of a custom `admin` role were silently never applied. The built-in protection of `admin` and `create-realm` now applies only to the server admin realm, as in Keycloak, also when that realm is renamed from `master`; on Keycloak before 26.0, which does not report the admin realm, it applies to a realm named `master`. `realm-management` client roles and the roles listed in `import.protected-roles.realm-roles` stay protected in every realm [#1861](https://github.com/adorsys/keycloak-config-cli/issues/1861)
- A file substitution that stands on its own line in a YAML file and includes YAML list items, for example `$(file:UTF-8:flows-$(env:STAGE).yml)` below `authenticationFlows:`, adds these items to the list again, as up to 6.5.1. The included lines are re-indented to the column of the substitution. Substitutions inside block scalars (`|` or `>`, also with a trailing comment) and all other substitutions are still applied to the parsed values, so multi-line values such as PEM keys keep working. Regression in 6.6.0 [#1797](https://github.com/adorsys/keycloak-config-cli/issues/1797)
- Importing several users that share an email address no longer fails with HTTP 400 when the realm has `duplicateEmailsAllowed: true`. The lookup by email, first and last name that detects a renamed user matched the user imported just before and tried to rename it. That lookup is now skipped when the realm allows duplicate emails, and it never matches a user that is itself declared in the import. Users are updated by the id of the user found on the server, so an `id` from a realm export of another instance no longer redirects the update [#1858](https://github.com/adorsys/keycloak-config-cli/issues/1858)
- Importing a realm whose `clients` contain `realm-management` with a `secret`, as in a realm export, no longer fails with `HTTP 403 Forbidden` on Keycloak 26.8.0+. Keycloak lets no admin read the secret of its internal clients (`realm-management`, and the `<realm>-realm` clients of the admin realm, which can be renamed from `master`), so their secret is no longer compared. For every other client the secret is still read, and a 403 there still fails the import. With `import.managed.client=full`, the `<realm>-realm` clients of a renamed admin realm are no longer deleted either; until now only those of a realm named `master` were protected [#1709](https://github.com/adorsys/keycloak-config-cli/issues/1709)
- Read all identity providers page by page instead of only the first page returned by Keycloak 23+ (100 by default), so recreating a top-level flow used as first or post broker login flow by more than 100 identity providers no longer fails with HTTP 500 [#1800](https://github.com/adorsys/keycloak-config-cli/issues/1800)
- `import.managed.sub-group=no-delete` now preserves sub-groups missing from the import when their top-level group remains imported [#1867](https://github.com/adorsys/keycloak-config-cli/issues/1867)
- Fix `NullPointerException` in SnakeYAML when a substitution in a YAML file returns a list or object (for example `"$(env:URIS)"` with a JSON array), and the `expected '<document start>'` parse error when a substituted value starts with `[` but is plain text (for example `[Test] Portal`). Regression in 6.6.0 [#1796](https://github.com/adorsys/keycloak-config-cli/issues/1796)
- Removing keys from map properties, such as group `attributes`, works again. Since 6.6.0, updates merged every nested map with the existing value, so keys removed from the import were kept. Identity provider `config` keeps its key-by-key merge, so partial identity provider updates still preserve the existing config [#1771](https://github.com/adorsys/keycloak-config-cli/pull/1771). Regression in 6.6.0
- Skip the update of the system client `realm-management` (and its protocol mappers and client scopes) with a warning when Keycloak refuses it with 403, instead of failing the whole import. Keycloak 26.7.0+ (and 26.6.6+) no longer allows any change to this client ([keycloak/keycloak#49427](https://github.com/keycloak/keycloak/issues/49427)); its authorization settings are still imported.
- With `import.managed.group=full` and remote state enabled (the default), groups that keycloak-config-cli did not create are no longer deleted while the remote state does not track any group yet, for example on the first import of a realm with manually created groups, or the first import after upgrading from a version before 6.5.0 [#1682](https://github.com/adorsys/keycloak-config-cli/issues/1682)
- Group import no longer lists every group of the realm for each group it looks up. Top-level groups are found with Keycloak's exact name search, and the full group list is only loaded with `import.managed.group=full`, so the cost of a group import depends on the import instead of the number of groups in the realm [#1681](https://github.com/adorsys/keycloak-config-cli/issues/1681)
- YAML workflows with an unquoted `on:` key can be imported. YAML 1.1 reads that key as the boolean `true`, so the import failed with `Unrecognized field "true"`; quoting it as `"on":` was required until now [#1667](https://github.com/adorsys/keycloak-config-cli/issues/1667)
- Signed JWT client assertions (`keycloak.client-assertion-file`) with `keycloak.grant-type=client_credentials` now work in the images for Keycloak 21 to 26.0. These images use a Keycloak admin client before 26.0.4, which requires a client secret for `client_credentials`, so keycloak-config-cli failed at startup with `clientSecret required with grant_type=client_credentials`.
- Importing client roles (`roles.client`) no longer lists every client of the realm in one request. The clients are read in pages of 100, so the import no longer runs past Keycloak's transaction timeout in realms with thousands of clients, where it failed with a `JsonMappingException` on the cut-off response [#1799](https://github.com/adorsys/keycloak-config-cli/issues/1799)
- Organization members past the first 10 are now taken into account. Keycloak returns only the first 10 members of an organization unless asked for more, so with `import.managed.organization=full` members past the first 10 were never removed, and with `no-delete` they were added again on every run. The members are now read in pages of 100 [#1802](https://github.com/adorsys/keycloak-config-cli/issues/1802)

## [6.6.0] - 2026-11-24

### Changed
- keycloak-config-cli now protects a default set of roles (realm roles `admin`, `create-realm`; all `realm-management` client roles) from being updated, deleted, or having their composites synced during import. Updates and deletes to these roles now stop being applied even on Keycloak versions that would previously have accepted them, since newer Keycloak versions (26.6.4+) reject such changes with HTTP 403. Configurable via `import.protected-roles.*`; set `import.protected-roles.mode=replace` with empty lists to fully opt out and restore the previous behaviour. (Modes are `add` (default) and `replace`.)

### Added
- Support organization groups (Keycloak 26.6+): an organization's `groups` (with `description`, `attributes`, `members` and nested `subGroups`) are created, updated and, with `import.managed.organization=full`, deleted. Undeclared properties are kept, an organization without `groups` (or with `groups: null`) is left untouched, `import.managed.organization=no-delete` only creates groups and adds members, and on older Keycloak versions declared groups are skipped with a warning [#1693](https://github.com/adorsys/keycloak-config-cli/issues/1693)
- Support signed JWT client assertions, including federated assertions from Kubernetes service accounts.
- Add `keycloak.authorization` property to pass a pre-acquired bearer token (raw, without `Bearer ` prefix), bypassing the grant-type login flow. No token refresh is attempted, so the token must remain valid for the entire run.
- Support for Keycloak 26.7.4 to fix [#1666](https://github.com/adorsys/keycloak-config-cli/issues/1666)
- Support for Keycloak 26.8.1 (default version, CI matrix, normalization baselines). Workflow test fixtures use day durations because Keycloak 26.8 rejects the `y` unit.
- Import Fine-Grained Admin Permissions V2 (Keycloak 26.2+) on the system-managed `admin-permissions` client, reconciling role, user, group, aggregate and scope permissions by name through Keycloak's dedicated FGAP V2 endpoints [#1659](https://github.com/adorsys/keycloak-config-cli/issues/1659)

### Fixed
- Fix known CVEs in the bundled Spring Framework (`spring-core` 6.2.11) and Logback (`logback-core` 1.5.25) by removing version overrides that downgraded them below the versions managed by Spring Boot 4.1.2 (Spring Framework 7.0.10, Logback 1.5.38) [#1660](https://github.com/adorsys/keycloak-config-cli/issues/1660)
- Fix PKIX errors when Keycloak uses a certificate from a private CA with the Docker image: PEM certificates (`.crt`) mounted under `/certificates` are now imported into the JVM truststore when `USE_SYSTEM_CA_CERTS=1` is set [#1298](https://github.com/adorsys/keycloak-config-cli/issues/1298)
- Fix `AccessDeniedException` when using JavaScript substitution in the Docker image; the GraalVM resource cache now uses the writable `/tmp/graalvm` directory [#1478](https://github.com/adorsys/keycloak-config-cli/issues/1478)
- Publish the Docker major-version alias tags (`<version>-<keycloak-major>`, `latest-<keycloak-major>`) only from the newest Keycloak version of each major line, so builds for older Keycloak versions no longer overwrite them [#1741](https://github.com/adorsys/keycloak-config-cli/issues/1741)
- Form-encode OAuth client secrets before HTTP Basic authentication so secrets containing reserved characters such as `+` are sent correctly; configured secrets must remain unencoded [#1751](https://github.com/adorsys/keycloak-config-cli/pull/1751)
- Accept a scalar value as shorthand for a one-element list in workflow step `with` parameters while retaining array support for multi-valued parameters [#1748](https://github.com/adorsys/keycloak-config-cli/pull/1748)
- Preserve multiline file contents, including embedded newlines, when substituting `$(file:UTF-8:...)` expressions in YAML block scalars [#1725](https://github.com/adorsys/keycloak-config-cli/pull/1725)
- Accept the derived `identityProviders[].types` field emitted by Keycloak 26.5+ exports in the bundled import schema; the field remains ignored during import [#1728](https://github.com/adorsys/keycloak-config-cli/pull/1728)
- Route raw user-profile updates through the configured Keycloak client so proxy, TLS, timeout and authentication settings are honored [#1680](https://github.com/adorsys/keycloak-config-cli/issues/1680)
- Omit unset request properties to avoid older servers rejecting unknown null-valued realm and user fields, while retaining null map entries needed to clear client authentication flow bindings.
- Fix root-level workflow `restartInProgress` / `cancelInProgress` being sent under names Keycloak does not read; accept both camelCase and kebab-case input and send the canonical kebab-case keys [#1669](https://github.com/adorsys/keycloak-config-cli/issues/1669).
- Remove throwaway private keys from bundled normalization baselines and restore Sonar analysis of those files [#1743](https://github.com/adorsys/keycloak-config-cli/issues/1743)
- Fix importing duplicate sub-flow authenticators when only the new execution has an authenticator config [#1671](https://github.com/adorsys/keycloak-config-cli/issues/1671)
- Fix Keycloak FGAP version detection using wrong feature names [#1610](https://github.com/adorsys/keycloak-config-cli/issues/1610)
- Fix `organizations` being silently ignored on Keycloak 26.4+. The `pre-keycloak26-6` Maven profile was `activeByDefault` and excluded the organization support classes (`OrganizationRepository`, `OrganizationImportService`) from compilation, so images built against Keycloak >= 26.4 shipped without organization support and dropped the `organizations` section with only a DEBUG log line. The organization classes now compile against the default admin client and are part of every build; compatibility profiles are activated explicitly per CI matrix entry (no more `activeByDefault`), and a warning is logged when an import declares organizations that cannot be applied [#1655](https://github.com/adorsys/keycloak-config-cli/issues/1655)
- Fix `$${javascript: ...}` expressions returning arrays or objects failing with `The Context is already closed` [#1653](https://github.com/adorsys/keycloak-config-cli/issues/1653)
- Fix organization import erasing the Keycloak 26.8 domain routing (`identityProviderAlias`, `autoRedirect`) on every run and failing to create an organization with a routed domain. Identity providers are now linked before the organization is updated, routing not declared in the import is kept, and an empty `identityProviderAlias` removes it [#1691](https://github.com/adorsys/keycloak-config-cli/issues/1691)
- Fix `Unrecognized field "types"` when importing or normalizing identity providers exported from Keycloak 26.5+ (`keycloak-client-common-synced` is now pinned to `keycloak.client.version` instead of the older version from the Keycloak BOM) [#1665](https://github.com/adorsys/keycloak-config-cli/issues/1665)
- Prevent querying all clients twice in `findClientComposites`
- Fix role change-detection issuing spurious updates on cross-instance imports by ignoring server-generated `id` and `containerId` when comparing realm and client roles (previously caused HTTP 403 failures on `admin`, `create-realm`, and `realm-management` roles on Keycloak 26.6.4+)
- Normalise `import.protected-roles.client-roles` map keys by trimming surrounding whitespace, so a key with leading/trailing spaces is stored (and later looked up) under its trimmed form rather than the raw key.

## [6.5.1] - 2026-05-22

### Added
- Add support for x509 client certificate authentication (mTLS) via `keycloak.tls.*` properties [#959](https://github.com/adorsys/keycloak-config-cli/issues/959)
- Add missing Keycloak baseline configurations for versions 21.1.2, 22.0.5, 26.1.0, 26.4.0, 26.5.5, and 26.5.7 [#1568](https://github.com/adorsys/keycloak-config-cli/issues/1568)

### Fixed
- Fix LDAP default mappers deletion on initial creation (when LDAP UserStorageProvider is created with an empty subComponents block, Keycloak's automatically generated default mappers are now correctly deleted) [#1514](https://github.com/adorsys/keycloak-config-cli/issues/1514)
- Fix regression under Keycloak FGAP V2 where authorization resource placeholders were eagerly stripped to bare UUIDs for custom clients (stripping is now safely scoped to internal admin clients only) [#1526](https://github.com/adorsys/keycloak-config-cli/issues/1526)
- Fix `NullPointerException` during normalization when optional fields like `keycloakVersion` or client `protocol` are missing from the exported JSON [#1536](https://github.com/adorsys/keycloak-config-cli/issues/1536)

### Fixed
- Fix Helm chart not being published to GitHub Pages on releases by publishing from tag pushes instead of main branch [#1356](https://github.com/adorsys/keycloak-config-cli/issues/1356)
- Fix organization pagination conflict when importing realms with more than 10 organizations [#1493](https://github.com/adorsys/keycloak-config-cli/issues/1493)
- Fix duplication of Identity Provider authorization resources (both `<uuid>` and `idp.resource.<uuid>`) when importing realm-management FGAP permissions [#1402](https://github.com/adorsys/keycloak-config-cli/issues/1402)
- Preserve declared `priority` on executions inside sub-flows (was silently reset to 0) [#1539](https://github.com/adorsys/keycloak-config-cli/issues/1539)

- Keycloak workflow API documentation differs from actual implementation [#1476](https://github.com/adorsys/keycloak-config-cli/pull/1476)
- Support for Keycloak 26.5.5 to fix [#1303](https://github.com/adorsys/keycloak-config-cli/issues/1303)
- Fix creation of custom first broker login flow and binding it to realm [#1481](https://github.com/adorsys/keycloak-config-cli/issues/1481)
- Fix post broker login flow recreation error by clearing post broker login flow alias (set to null) [#1492](https://github.com/adorsys/keycloak-config-cli/issues/1492)


### Security
- Update assertj-core from 3.26.3 to 3.27.7 (CVE-2026-24400, XXE vulnerability)
- Update jackson from 2.17.2 to 2.21.1 (GHSA-72hv-8253-57qq, async parser DoS vulnerability)[#1449](https://github.com/adorsys/keycloak-config-cli/issues/1449)
- Update logback from 1.5.18 to 1.5.25 (CVE-2025-11226, CVE-2026-1225, GHSA-qqpg-mvqg-649v)
- Update commons-lang3 from 3.17.0 to 3.18.0 (CVE-2025-48924, uncontrolled recursion)
- Update nimbus-jose-jwt from 10.0 to 10.0.2 (CVE-2025-53864, DoS via nested JSON)
- Update rhino from 1.7.7.2 to 1.8.1 (CVE-2025-66453, DoS via toFixed())

## [6.5.0] - 2026-03-12

### Security
- Fix secrets leak in HTTP debug logs - passwords, tokens, and credentials are now sanitized when `LOGGING_LEVEL_HTTP=debug` is enabled [#1302](https://github.com/adorsys/keycloak-config-cli/issues/1302)

### Added
- Track groups in remote-state to prevent deletion of groups created outside config-cli (e.g., via Keycloak UI) [#1400](https://github.com/adorsys/keycloak-config-cli/issues/1400)
- Add subGroups as managed import properties [#1294](https://github.com/adorsys/keycloak-config-cli/pull/1294)
- Enhance getting all Clients to remove Flow Override by using pagination by 100 to avoid timeout [#1384](https://github.com/adorsys/keycloak-config-cli/issues/1384)
- JavaScript variable substitution support in configuration files [#934](https://github.com/adorsys/keycloak-config-cli/issues/934)
- Allow configuring Standard Token Exchange on clients via client attributes (including refresh token mode)[#1428](https://github.com/adorsys/keycloak-config-cli/pull/1439)
- Add support for importing and managing Keycloak Organizations (including identity providers and members)
- Add support for Keycloak Workflows management
- Add option to configure ignored user properties during user update (`--import.behaviors.user-update-ignored-properties`) [#910](https://github.com/adorsys/keycloak-config-cli/issues/910)
- Add optional merge mode for user realm roles and groups during import (`--import.users.merge-roles`, `--import.users.merge-groups`)[#1293](https://github.com/adorsys/keycloak-config-cli/issues/1293)
- Add support for `defaultValue` property in user profile attributes (Keycloak 26.4.0+) [#1330](https://github.com/adorsys/keycloak-config-cli/issues/1330)

### Fixed
- fix issue FGAP returns 501 Not implemented for keycloak-26.2.0+ [#1305](https://github.com/adorsys/keycloak-config-cli/issues/1305)
- Prevent unnecessary authentication flow recreation when only realm-level properties change [#875](https://github.com/adorsys/keycloak-config-cli/issues/875)
- Fix bug where `clientProfiles` and `clientPolicies` were erased when importing multiple realm configuration files
- Fix Keycloak compatibility by stripping `clientProfiles` and `clientPolicies` from top-level realm updates
- Improve idempotency for OTP policy, state, and checksum updates to avoid redundant realm updates
- Fix issue where empty or null composite realm roles were not being cleared during import
- Fix Keycloak client library compatibility by setting `FAIL_ON_UNKNOWN_PROPERTIES=false` in JacksonProvider for backward compatibility with different Keycloak server versions
- Increase code point limit to 500MB for import and normalization processes
- Catch http error 500 from Keycloak when delete Flow trigger the error [#1389](https://github.com/adorsys/keycloak-config-cli/issues/1389)
- Fix exception in 'isDefaultRole' when description is null
- Avoid timeout from Keycloak when importing into realm with large amount of groups [#1397](https://github.com/adorsys/keycloak-config-cli/issues/1397)

- Fix issue where import stop on removal of authenticator config already missing [#1382](https://github.com/adorsys/keycloak-config-cli/issues/1382)
- Fix authorization import order: create scopes before resources to ensure proper binding and prevent HTTP 403 errors [#1008](https://github.com/adorsys/keycloak-config-cli/issues/1008)


### Added
- Explicitly set the class loader in parallel forEach consumers

### Fixed
- Fix `ClassNotFoundException: org.jboss.resteasy.client.jaxrs.internal.proxy.ProxyBuilderImpl` exception when using parallel imports [#1107](https://github.com/adorsys/keycloak-config-cli/issues/1107)

## [6.4.1] - 2026-01-28


### Added
- Enhance contributing guidelines and README for clarity and community engagement [#1340](https://github.com/adorsys/keycloak-config-cli/issues/1340)
- Improved JSON schema with strict key and type validation [#1122](https://github.com/adorsys/keycloak-config-cli/issues/1122):
    - `additionalProperties: false` at root and all nested objects to reject unknown keys
    - Explicit types for all properties (string, integer, boolean, array, object)
    - Descriptions for all properties for better error messages
    - ~200 realm properties from Keycloak OpenAPI specification
    - 20+ nested definitions (Client, User, Group, Role, AuthenticationFlow, etc.)
    - IDE validation support (VS Code, IntelliJ IDEA)
    - CI/CD validation support with tools like ajv-cli

### Fixed
- Fix password policy violations gracefully during user import [#1112](https://github.com/adorsys/keycloak-config-cli/issues/1112)
- fix issue FGAP returns 501 Not implemented for keycloak-26.2.0+ [#1305](https://github.com/adorsys/keycloak-config-cli/issues/1305)
- Fix 403 Forbidden errors in CI/CD for Keycloak 26.x [#1307](https://github.com/adorsys/keycloak-config-cli/issues/1307)

## [6.4.0] - 2025-02-21
### Added
- Allow a user's username to be updated through the config [#810](https://github.com/adorsys/keycloak-config-cli/issues/810)


## [6.3.0] - 2025-02-03
### Added
- Improve error logging for Keycloak responses  [1270](https://github.com/adorsys/keycloak-config-cli/issues/1270)

### Fixed
- Fix high level CVE (CVE-2024-38807)

### Fixed
- fix chart publish failure
### Added
- Added JSON schema for configuration validation, improving developer experience and ensuring configuration correctness [#1122](https://github.com/adorsys/keycloak-config-cli/issues/1122). This includes:
    - Integration of an external Keycloak import JSON schema.
    - Updates to example configuration files (`contrib/example-config/benchmark.yaml`, `contrib/example-config/userprofile.yaml`) to conform to the new schema.
    - Enhanced boolean property validation in the schema for clearer error messages.
    - New documentation (`docs/SCHEMA_USAGE.md`) on schema usage in IDEs, CI/CD, and code reviews.
    - New example configuration files (`src/main/resources/test.json`, `src/main/resources/test.yaml`).
- added migration guide for keycloak 25.0.1 [#1072](https://github.com/adorsys/keycloak-config-cli/issues/1072)


### Fixed
-  Fix Service Account User always triggers UPDATE USER event [#878](https://github.com/adorsys/keycloak-config-cli/issues/878)

### Added
- Publish charts with github pages [#941](https://github.com/adorsys/keycloak-config-cli/issues/941)
- Support for Keycloak 26.1
- Ignore unknown json properties from newer Keycloak versions  [#1265](https://github.com/adorsys/keycloak-config-cli/issues/1265)

### Fixed
-  Fix Initial Credentials Causes Update [819](https://github.com/adorsys/keycloak-config-cli/issues/819)


## [6.2.1] - 2024-12-05
### Fixed
- Fix ci failure actions/upload-artifact@v4 new public artifacts are no longer accessible
## [6.2.0] - 2024-12-03
### Fix Fails to delete authentication flow when it's referenced as an IdP [#868](https://github.com/adorsys/keycloak-config-cli/issues/868)
-
## Fixed
- otpPolicyAlgorithm ignored during import [#847](https://github.com/adorsys/keycloak-config-cli/issues/847)

### Added

- Added Navigation in the readme [#1187](https://github.com/adorsys/keycloak-config-cli/issues/1187)
### Added
- Improve documentation of managed resources, particularly user federations [#826](https://github.com/adorsys/keycloak-config-cli/issues/826)

- Added Navigation in the readme [#1099](https://github.com/adorsys/keycloak-config-cli/issues/1099)

### Added
- improved logging for realm retrieval errors [#1010](https://github.com/adorsys/keycloak-config-cli/issues/1010)
### Fixed
- Fix required action import handling for no-delete option [#834](https://github.com/adorsys/keycloak-config-cli/issues/834)


### Fixed
- Fix to manage Remote state import for clientscopes and scopeMappings [#1012](https://github.com/adorsys/keycloak-config-cli/issues/1012)

### Fixed
- Fixed to delete protocol mappers if not in the import[#746](https://github.com/orgs/adorsys/projects/5/views/1?pane=issue&itemId=80856370&issue=adorsys%7Ckeycloak-config-cli%7C746)

### Fixed
- Allow environment variables from existing secrets [#822](https://github.com/adorsys/keycloak-config-cli/issues/822)

### Fixed
- Fix  versioning in artifact to contain the correct keycloak version [#1097](https://github.com/adorsys/keycloak-config-cli/issues/1097)

- Updated CI to use Keycloak 26.0.5

### Fixed

- Allow executions of same provider with different configurations in Sub-Auth-Flows
- Fix enabling a realm clears the value of eventsExpiration
- Display names and icon URIs of authorization scopes are now imported alongside scope name

## [6.1.11] - 2024-10-14

- Fix env.JAVA_HOME test failures by ensuring env is set before build

## [6.1.10] - 2024-10-04


- Fixed securityContext entries in job template


- Added support for User Profile Setting: `unmanagedAttributePolicy`

- Crash after inserting more than 100 roles in realm-management authorization
  [#1090](/adorsys/keycloak-config-cli/issues/1090):

- NPE when using custom policy in AuthorizationPolicy [#1095](/adorsys/keycloak-config-cli/issues/1095):

- Fix Keycloak startup issue with admin-fine-grained-authz feature flag

## [6.1.7] - 2024-09-30

## [6.1.6] - 2024-07-26


## [6.1.5] - 2024-06-27

## [6.1.3] - 2024-06-27

## [6.1.2] - 2024-06-27

## [6.1.1] - 2024-06-27

## [6.1.0] - 2024-06-26
- Updated CI to use Keycloak 25.0.1
- Identity Providers are now updated using the name of policies, scopes and resources

### Added
- Alias docker tags without Keycloak minor/patch version

### Fixed
- Importing more than 10 subgroups into a realm

## [6.0.2] - 2024-06-17
- Restored versioning

## [6.0.1] - 2024-06-12

## [6.0.0] - 2024-06-10
- Changed Java target version and temurin to 21
- Several dependency updates
- Reassured compatibility with 19.0.3-legacy
- Updated CI to use Keycloak 24.0.5

### Breaking
- Upgrade to Spring Boot 3
    - This affects the capability of the path matcher

- Added option to calculate checksum for each import file ([#1015](https://github.com/adorsys/keycloak-config-cli/issues/1015))

## [5.12.0] - 2024-03-28
- Added support for managing message bundles

## [5.11.1] - 2024-03-12
- fixed github actions workflow permissions

## [5.11.0] - 2024-03-12
- Updated CI to use Keycloak 24.0.1
- Updated CI to use Keycloak 23.0.7
- Changed briefRepresentation from false to true (mistakenly considered full: [#25096](https://github.com/keycloak/keycloak/issues/25096))
  - Removes compatibility of Versions 23.0.0, 23.0.1, 23.0.2 and 23.0.3
- Using getGroupByPath again after being fixed ([#25111](https://github.com/keycloak/keycloak/issues/25111))

### Fixed
- Corrected name of CLI option `--import.files.locations` in docs

### Fixed
- The client policies in the configuration are applied during client import and configuration.

## [5.10.0] - 2023-12-12
- Updated CI to use Keycloak 23.0.1
- Added correct spelling of "authenticatorFlow" in all import files
- Treating default-roles-${realm} as default role even with changed description
- Supporting new group handling, also loading sub groups manually
- Supporting new user profile configuration (UPConfig)
- Removed deprecated authenticator "registration-profile-action" from tests
- Extended maven-replacer-plugin with breaking changes
- Using util classes as replacement strategy for breaking changes (GroupUtil, SubGroupUtil)

## [5.9.0] - 2023-10-13
- Updated CI to use Keycloak 22.0.4

### Added
- Support for managing `Client Authorization Policies` like other resources by configuring `import.managed.client-authorization-policies=<full|no-delete>`. This prevents deletion of remote managed policies.
- Support for managing `Client Authorization Scopes` like other resources by configuring `import.managed.client-authorization-scopes=<full|no-delete>`. This prevents deletion of remote managed scopes.

### Changed
- Fix issue [#907](/adorsys/keycloak-config-cli/issues/907):
  - add missing dependency jakarta.xml.bind-api
  - lower logstash version from 7.4 to 7.2: 7.2 is the last version to support logback 1.2, which is the version required for Spring and other components used here
## [5.8.0] - 2023-07-14

### Added
- Support for Keycloak 22

### Changed
- Migrated from Java EE to Jakarta EE
- Migrated imports of javax packages to jakarta packages
- Upgraded Spring Boot to 2.7.13

## [5.7.0] - 2023-07-14

### Changed
- Refactored support for user profile updates
- Attribute groups are now allowed in the `userProfile` property in json import. The format to import User Declarative Profile attributes (and attribute groups) has slightly changed. To migrate to the new format:
    - transform the `userProfile` property to a JSON object with two properties: `attributes` and `groups`
    - copy the JSON array of the old `userProfile` property to the new `userProfile.attributes` property
    - create a new JSON array for the `userProfile.groups` property (containing the attribute groups definitions)
    - in the end, the `userProfile` property should match the content of the "JSON editor" tab in the "Realm settings > User profile" page from the Keycloak admin console
- Add support for managing client-policies

## [5.6.1] - 2023-03-05

## [5.6.0] - 2023-03-05

### Added
- Added support for keycloak 21

### Changed
- Upgraded to latest keycloak 20 bugfix version

### Fixed
- Consider all authentication subflows during updates.

## [5.5.0] - 2022-11-12

### Added
- Added support for keycloak 20
- Realm export scripts now use the new kc.sh export command

### Removed
- Support for Keycloak 16

## [5.4.0] - 2022-11-07

### Added
- Added latest Keycloak 19.0.3 library
- Added support for managing user profiles

## [5.3.1] - 2022-08-02

### Added
- Added latest Keycloak 19.0.1 library

## [5.3.0] - 2022-07-28

### Added
- Support for Keycloak 19

### Removed
- Support for Keycloak 15

## [5.2.2] - 2022-07-25

### Added
- Added latest Keycloak 18.0.2 library

### Fixed
We now also consider auth flows referenced by post-broker login flow Identity Provider configurations for flow in-use checks.

## [5.2.1] - 2022-06-20

### Added
- Added latest Keycloak 18.0.1 library

## [5.2.0] - 2022-05-06

### Added
- Added Keycloak 18 support

## [5.1.0] - 2022-04-08

### Added

- Dump realm configuration on trace log level

## [5.0.0] - 2022-03-25

### Notes

A lot of import properties are added over the years. this major release of keycloak will reorder all properties. You will find a translation table below.

### Added

- Support for managing fine-grained authorization rules with placeholders to reference identity providers by alias, realm role by name and groups by full path

### Changed

- Docker base images changed from `openjdk` to `eclipse-temurin`
- Refactored import properties.
    - `import.force=true` -> `import.cache.enabled=false`
    - `import.cache-key` -> `import.cache.key`
    - `import.path` -> `import.files.locations`
    - `import.hidden-files` -> `import.files.include-hidden-files`
    - `import.exclude` -> `import.files.excludes`
    - `import.file-type` -> removed
    - `import.state` -> `import.remote-state.enabled`
    - `import.state-encryption-key` -> `import.remote-state.encryption-key`
    - `import.state-encryption-salt` -> `import.remote-state.encryption-salt`
    - `import.var-substitution` -> `import.var-substitution.enabled`
    - `import.var-substitution-in-variables` -> `import.var-substitution.nested`
    - `import.var-substitution-undefined-throws-exceptions` -> `import.var-substitution.undefined-is-error`
    - `import.var-substitution-prefix` -> `import.var-substitution.prefix`
    - `import.var-substitution-suffix` -> `import.var-substitution.suffix`
    - `import.remove-default-role-from-user` -> `import.behaviors.remove-default-role-from-user`
    - `import.skip-attributes-for-federated-user` -> `import.behaviors.skip-attributes-for-federated-user`
    - `import.sync-user-federation` -> `import.behaviors.sync-user-federation`
- Changed loading of directories
    - `path/to/dir` -> `path/to/dir/*`
- Changed loading of zip files
    - `path/to/file.zip` -> `zip:file:path/to/file.zip!**/*`

### Fixed

- import path contains `..`

### Removed

- Java 8 Support
- `customImport` property in json import.
- Directory import. Use `dir/*` instead `dir/`
- Support for zip files from http locations
- `import.file-type`. Import files will always be parsed with YAML parser. JSON files are YAML compatible.

## [4.9.0] - 2022-03-21

### Added

- Support for managing fine-grained authorization rules with placeholders to reference identity providers by alias, realm role by name and groups by full path

### Changes

- Remove `v` prefix docker image tags.

## [4.8.1] - 2022-03-09

### Fixed

- Docker Image for Keycloak 14, 15, 16 contains the version for Keycloak 17

## [4.8.0] - 2022-03-06

### Added

- Support for managing `Client Authorization Resources` like other resources by configuring `import.managed.client-authorization-resources=<full|no-delete>`. This prevents deletion of remote managed resources.
- Support for managing fine granted authorization rules with placeholders to reference clients by client id.

### Changes

- Compile keycloak-config-cli inside docker build to avoid the requirement to run maven before

### Fixed

- Manage  `Client Authorization` without define a `clientId` in import realm.

## [4.7.0] - 2022-02-14

### Added

- Added Keycloak 17 support, drop Keycloak 13 support
- Allow spring boot properties in string substitution.
- Supports YAML anchors in realm import file

### Fixed

- 404 not found, if roles have nested composites

## [4.6.1] - 2022-01-17

### Fixed

- NoClassDefFoundError: org/apache/commons/lang3/StringUtils if IMPORT_VARSUBSTITUTION=true

## [4.6.0] - 2022-01-16

### Added

- Support logout with confidential client if grant_type=password is used.
- Make read and connect timeout of Resteasy client configurable (defaults stay the same as before)

### Changes

- Add `--import.validate` flag to disable pre validation checks inside keycloak-config-cli.
- Change maven wrapper to official one (https://maven.apache.org/wrapper/)

### Fixed

- Skip logout if grant_type=client_credentials is used

## [4.5.0] - 2021-12-19

### Added

- Added Keycloak 16 support, drop Keycloak 12 support
- Support for multiple realm definitions inside one YAML file.
- Workaround for creating client authorization resources, if a username is defined an owner through `owner.name`. Keycloak [excepts](https://github.com/keycloak/keycloak/blob/bfce612641a70e106b20b136431f0e4046b5c37f/server-spi-private/src/main/java/org/keycloak/models/utils/RepresentationToModel.java#L2647-L2649) `owner.id` here instead `owner.name`. See [#589](https://github.com/adorsys/keycloak-config-cli/pull/589)

## [4.4.0] - 2021-12-04

### Added

- Cookie Management for http client to support clustered environments with cookie based sticky sessions
- Raise an exception, if authenticator is defined for a basic-flow execution
- Support for managing `Client Scope Mappings` like other resources by configuring `import.managed.client-scope-mapping=<full|no-delete>`.
- Configuration profile for RedHat's maven repository to fetch RH SSO compatible keycloak versions

### Changes

- Use java 17 as default and use docker image `openjdk:17-slim`

### Fixed

- Stale client level roles assignment on a user, if the client is not present in the `clientRoles` JSON object in the config file.
  The Keycloak default client roles (e.g. realm-management) will remain untouched though.

## [4.3.0] - 2021-09-28

### Added

- Docker Images for arm64
- Managed realm level `defaultDefaultClientScopes` and `defaultOptionalClientScopes`

### Changes

- Introduce maven wrapper (`./mvnw`) to easy access maven for non developers

## [4.2.0] - 2021-08-09

### Added

- Support initial user password (only set doing user creation). See [docs/FEATURE.md](docs/FEATURES.md) for more information.
- Flag `import.skip-attributes-for-federated-user` to set user attributes to `null` for federated users. Defaults to `false`.
- Validate composite client roles

### Fixed

- Update subComponents if config of parent is equal

## [4.1.0] - 2021-07-31

### Added

- Keycloak 15 support
- Print a warning if local keycloak-config-cli and keycloak are incompatible.
- Terminate admin-cli session through `logout` REST endpoint

### Fixed

- Realm attributes in configuration file overwrite the realm's state when the realm is updated.
- Custom realm attributes not updatable.

### Removed

- Keycloak 11 support

## [4.0.1] - 2021-06-19

### Changed

- Set `import.var-substitution-prefix=$(` and `import.var-substitution-suffix=)` as default to prevent incompatibility with keycloak variables. This
  change forgotten in release 4.0.0.

## [4.0.0] - 2021-06-18

### Breaking

- New keycloak support policy: keycloak-config-cli will officially support the 4 latest keycloak versions. In the future, if a new keycloak version is
  out, the oldest version will be removed without bump the major version of keycloak-config-cli
- New defaults: `import.var-substitution-prefix=$(` and `import.var-substitution-suffix=)` to prevent incompatibility with keycloak variables.
  TL;DR: If you import file containers variables like `${env:USERNAME}`, you have to replace them with `$(env:USERNAME)`.

### Added

- JSON logging
- Support Keycloak 14
- User federation can be automatically synchronized with `import.sync-user-federation` set to `true`
- New flag `import.remove-default-role-from-user`. Default to `false`.
  Keycloak 13 attach a default role named `default-role-$REALM` that contains some defaults from any user.
  Previously keycloak-config-cli remove that default role, if the role not defined inside the import json.
  The flag prevents keycloak-config-cli from exclude `default-roles-$REALM` from removal logic. This results that it's not longer possible to explicit
  remove the role from a user, if this flag set to `true`.

### Fixed

- Exclude `default-roles-$REALM` from user realm role removal

### Removed

- Support Keycloak 9
- Support Keycloak 10

## [3.4.0] - 2021-05-12

### Added

- Support for Keycloak 13
  _Note_: If you get an error like `client already exists` or `java.lang.IllegalStateException: Session/EntityManager is closed`, it's not an error in keycloak-config-cli. See https://issues.redhat.com/browse/KEYCLOAK-18035
- Define custom var substitution prefix and suffix through `import.var-substitution-prefix` and `import.var-substitution-suffix`.
  This prevents conflicts with keycloak builtin variables.
  Default to `${` and `}` and will be changed to `$(` and `)`. in keycloak-config-cli 4.0.
- News image tag call `edge-build` that compile keycloak-config-cli run runtime. This useful to run keycloak-config-cli against unsupported keycloak versions.
- Keycloak images additionally pushed to quay.io

### Fixed

- Versions specific images of keycloak-config-cli are not exists with keycloak version variations.

## [3.3.1] - 2021-05-04

### Fixed

- 409 Conflict on importing client role that already exists but not in state.

## [3.3.0] - 2021-04-24

### Added

- Do not reset eventsEnable if missing in import
- Client secrets mapping on the client scopes with the `clientScopeMappings`.

### Fixed

- Undetermined treatment of a client without the client id specified.
- Provisioning of a client with service account enabled when the `registrationEmailAsUsername` flag for the realm is set to `true`.

## [3.2.0] - 2021-03-12

### Added

- Support for `defaultGroups`

### Changed

- Using adoptopenjdk/openjdk11:alpine-jre as base image instead openjdk to reduce image footprint and vulnerabilities.

## [3.1.3] - 2021-03-08

### Fixed

- Add `v` prefix to docker images (restore breaking change)

## [3.1.2] - 2021-03-08

### Fixed

- Docker builds inside release pipeline
- 400 Bad Request while deleting a used client scope

## [3.1.1] - 2021-03-07

### Changed

- Bump keycloak from 12.0.3 to 12.0.4

### Fixed

- Forbidden error while create a new realm with a keycloak service account.
- Do not try to remove effective user roles

## [3.1.0] - 2021-02-18

### Added

- `wget` inside docker container
- If `keycloak.grant-type` is set to `client_credentials` the tool can use client_id and client_secret for obtaining its OAuth tokens (
  default: `password`)
- The `keycloak.client-secret` can now be set for confidential OAuth clients (and it's required for the `client_credentials` flow together with
  an `keycloak.client-id` referring an OAuth client which supports the client_credentials OAuth flow).
- import.path accepts now zip files and remote locations (http)

### Changed

- Default development branch renamed from `master` to `main`
- The docker tag `master` has been renamed to `edge`
- Bump keycloak from 12.0.2 to 12.0.3

### Fixed

- Cleanup old authenticator configs
- Ordering and execution flow authentication config if multiple execution have the same authenticator.

## [3.0.0] - 2021-01-20

### Breaking

- keycloak-config-cli does not auto append `/auth/` to the keycloak path.
- Role and Clients are `fully managed` now. See: [docs/MANAGED.md](docs/MANAGED.md). _Take care while upgrade exist keycloak instances_. This upgrade should be tested carefully on existing instances. If `import.state` is enabled, only roles and clients created by keycloak-config-cli will be deleted. Set `--import.managed.role=no-delete` and `--import.managed.client=no-delete` will restore the keycloak-config-cli v2.x behavior.

### Added

- Support for Keycloak 12.0.1

### Changed

- Set `import.managed.role` and `import.managed.client` to `full` as default
- Remove experimental native builds
- Update to Resteasy to 4.5.8.Final

### Fixed

### Removed

- Support for Keycloak 8
- Auto append `/auth/` url

## [2.6.3] - 2020-12-09

### Changed

- Update Spring Boot to 2.4.0

### Fixed

- On client import `defaultClientScopes` and `optionalClientScopes` are ignored on existing clients.
- Prevent 409 Conflict error with users if "email as username" is enabled

## [2.6.2] - 2020-11-18

### Fixed

- On client import `defaultClientScopes` and `optionalClientScopes` are ignored if referenced scope does not exist before import.

## [2.6.1] - 2020-11-17

### Fixed

- Pipeline related error inside release
  process. [GitHub Blog](https://github.blog/changelog/2020-10-01-github-actions-deprecating-set-env-and-add-path-commands/)

## [2.6.0] - 2020-11-17

### Added

- If `import.state-encryption-key` is set, the state will be stored in encrypted format.
- If 'import.var-substitution-in-variables' is set to false var substitution in variables is disabled (default: true)
- If 'import.var-substitution-undefined-throws-exceptions' is set to false unknown variables will be ignored (default: true)

### Changed

- Pre validate client with authorization settings
- Update to Keycloak 11.0.3

### Fixed

- Calculate import checksum after variable substitution
- Ignore the id from imports for builtin flows and identityProviderMappers if resource already exists
- Fix [KEYCLOAK-16082](https://issues.redhat.com/browse/KEYCLOAK-16082)
- Can't manage user membership of subgroups

## [2.5.0] - 2020-10-19

### Added

- Roles are fully managed now and could be deleted if absent from import (disabled by default)
- Clients are fully managed now and could be deleted if absent from import (disabled by default)
- client scope mapping can be managed through keycloak-config-cli

### Changed

- **DEPRECATION:** Auto append `/auth` in server url.

### Fixed

- Required action providerId and alias can be different now
- ProviderId of required actions can be updated now

## [2.4.0] - 2020-10-05

### Added

- Builds are now reproducible.
- Provide checksums of prebuild artifacts.
- `import.var-substitution=true` to enable substitution of environment variables or system properties. (default: false)
- Multiple file formats could be detected by file ending
- HTTP Proxies now supported. Use `-Dhttp.proxyHost` and `-Dhttp.proxyHost` to specify proxy settings.

### Fixed

- On directory import, the order of files is consistent now. (default ordered)
- Allow custom sub paths of keycloak.

## [2.3.0] - 2020-09-22

### Added

- Allow loading Presentations (like RealmRepresentation) externally.
  See [docs](https://github.com/adorsys/keycloak-config-cli/blob/main/contrib/custom-representations/README.md) for more information.
- Update flow descriptions form builtin flows

### Changed

- Update to Keycloak 11.0.2
- Update to Resteasy to 3.13.1.Final

### Fixed

- Fix update `authenticationFlowBindingOverrides` on clients [issue-170](https://github.com/adorsys/keycloak-config-cli/issues/170)
- Fix creation clientScopes with protocolMappers [issue-183](https://github.com/adorsys/keycloak-config-cli/issues/183)
- Fix could not update default clientScopes with protocolMappers [issue-183](https://github.com/adorsys/keycloak-config-cli/issues/183)

## [2.2.0] - 2020-08-07

### Added

- Add support for clients with fine-grained authorization

## [2.1.0] - 2020-07-23

### Added

- Keycloak 11 support

### Changed

- Implement checkstyle to ensure consistent coding style.

### Fixed

- Subflow requirement forced to ‘DISABLED’ when importing multiple subflows

## [2.0.2] - 2020-07-15

### Fixed

- Realm creation with an idp and custom auth flow results into a 500 HTTP error

## [2.0.1] - 2020-07-09

### Fixed

- Incorrect Docker entrypoint. Thanks to jBouyoud.

## [2.0.0] - 2020-07-05

### Breaking

- The availability check in docker images based on a shell script. The functionality moved into the application now.
- The availability check is disabled by default and can be re-enabled with `keycloak.availability-check.enabled=true`.
- `import.file` is removed. Use `import.path` instead for files and directories.
- `keycloak.migrationKey` is removed. Use `import.cache-key` instead.
- `keycloak.realm` is removed. Use `import.login-realm` to define the realm to login.
- If you have defined requiredActions, components, authentications flows or subcomponents in your realm configure, make sure you have defined all in
  your json files. All not defined actions will remove now by keycloak-config-cli unless `import.state=true` is set (default).
  See: [docs/MANAGED.md](docs/MANAGED.md)

### Added

- Create, Update, Delete IdentityProviderMappers
- Support for only updating changed IdentityProviders
- Support for managed IdentityProviders
- Manage group membership of users
- Parallel import (only some resources are supported. To enable use `--import.parallel=true`)
- Don't update client if not changed
- Don't update components config if not changed
- Don't update realm role if not changed
- Added Helm Chart
- Support yaml as configuration import format. (`--import.file-type=yaml`)
- In some situations if Keycloak gives 400 HTTP error, pass error message from keycloak to log.
- Allow updating builtin flows and executions (keycloak allows to change some properties)
- Remove authentications config from keycloak if not defined in realm
- PMD for static source code analysis
- _Experimental_ GraalVM support. Run keycloak-config-cli without Java!
- Throw errors on unknown properties in config files
- Add, update and remove clientScopes (thanks @spahrson)
- Remove required actions if they not defined in import json.
- Remove components if they not defined in import json.
- Remove subcomponents if they not defined in import json.
- Remove authentication flows if they not defined in import json.
- Control behavior of purging ressource via `import.manage.<type>` property. See: [docs/MANAGED.md](docs/MANAGED.md)
- State management for `requriedActions`, `clients`, `components`

### Changed

- Handle exit code in a spring native way.
- Improve error handling if keycloak returns a non 2xx http error
- The availability check in docker images is off by default. Re-enable with `keycloak.availability-check.enabled`.
- `WAIT_TIME_IN_SECONDS` is replaced by `keycloak.availability-check.timeout`.
- Set user to 1001 in Dockerfile
- Bump Keycloak from 8.0.1 to 8.0.2
- Define jackson version in pom.xml to avoid incompatibilities between `jackson-bom` and `keycloak-config-cli` dependencies.
- Reduce docker image size
- Bump SpringBoot from 2.2.7 to 2.3.1
- Bump keycloak from 10.0.0 to 10.0.2
- Used keycloak parent pom instead manage versions of 3rd party libs
- Add experimental profile for spring native builds
- Human friendly error messages instead stack traces if log level is not debug.
- SHA2 instead SHA3 is now used for config checksums
- Rename `keycloak.migrationKey` to `import.cache-key` instead.
- Rename `keycloak.realm` to `import.login-realm` instead.

### Fixed

- Fix import crash if last import crashed while a temporary flow was used.
- Do not delete authenticatorConfigs from builtin flows
- Don't update client if protocolMappers are not changed
- Don't update clientScope if protocolMappers are not changed
- Don't update groups config if subGroups are not changed
- Authentication configs in non-top-level flow are not created.
- Updating `protocolMappers` on `clients`

### Removed

- `import.file` parameter

## [1.4.0] - 2020-04-30

### Added

- AuthenticatorConfig support (thanks @JanisPlots)
- Keycloak 10 support

### Changed

- Bump keycloak 9.0.3

### Fixed

- Fix spotbugs and sonar findings

## [1.3.1] - 2020-04-02

### Changed

- Bump Spring Boot version to 2.2.5
- Bump maven-javadoc-plugin from 3.1.1 to 3.2.0

### Fixed

- Use username filter for updating users, too.

## [1.3.0] - 2020-03-27

### Added

- Add and update groups
- Update composites in roles

### Changed

- Add copyright header to all java classes
- Bump Keycloak to 9.0.2

## [1.2.0] - 2020-03-15

### Added

- Implement migrationKey property for different config files per realm
- Implement identity providers

### Changed

- Add @SuppressWarnings("unchecked")
- Migrate to maven single module
- Use TestContainers

### Fixed

- Correct username on import

## [1.1.2] - 2020-02-25

### Changed

- Use Java 8 inside container again

## [1.1.1] - 2020-02-25

### Fixed

- Re-add Keycloak 8

## 1.1.0 - 2020-02-25

### Added

- Keycloak 9 support

### Changed

- Use Java 11 inside container
- Bump hibernate-validator from 6.0.13.Final to 6.1.0.Final

<!-- @formatter:off -->




[Unreleased]: https://github.com/adorsys/keycloak-config-cli/compare/v6.6.0...HEAD
[6.6.0]: https://github.com/adorsys/keycloak-config-cli/compare/v6.5.1...v6.6.0
[6.5.1]: https://github.com/adorsys/keycloak-config-cli/compare/v6.5.0...v6.5.1
[6.5.0]: https://github.com/adorsys/keycloak-config-cli/compare/v6.4.1...v6.5.0
[6.4.1]: https://github.com/adorsys/keycloak-config-cli/compare/v6.4.0...v6.4.1
[6.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v6.3.0...v6.4.0
[6.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v6.2.1...v6.3.0
[6.2.1]: https://github.com/adorsys/keycloak-config-cli/compare/v6.2.0...v6.2.1
[6.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/vFixed...v6.2.0
[Fixed]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.11...vFixed
[6.1.11]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.10...v6.1.11
[6.1.10]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.7...v6.1.10
[6.1.7]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.6...v6.1.7
[6.1.6]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.5...v6.1.6
[6.1.5]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.3...v6.1.5
[6.1.3]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.2...v6.1.3
[6.1.2]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.1...v6.1.2
[6.1.1]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.0...v6.1.1
[6.1.0]: https://github.com/adorsys/keycloak-config-cli/compare/v6.0.2...v6.1.0
[6.0.2]: https://github.com/adorsys/keycloak-config-cli/compare/v6.0.1...v6.0.2
[6.0.1]: https://github.com/adorsys/keycloak-config-cli/compare/v6.0.0...v6.0.1
[6.0.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.12.0...v6.0.0
[5.12.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.11.1...v5.12.0
[5.11.1]: https://github.com/adorsys/keycloak-config-cli/compare/v5.11.0...v5.11.1
[5.11.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.10.0...v5.11.0
[5.10.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.9.0...v5.10.0
[5.9.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.8.0...v5.9.0
[5.8.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.7.0...v5.8.0
[5.7.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.6.1...v5.7.0
[5.6.1]: https://github.com/adorsys/keycloak-config-cli/compare/v5.6.0...v5.6.1
[5.6.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.5.0...v5.6.0
[5.5.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.4.0...v5.5.0
[5.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.3.1...v5.4.0
[5.3.1]: https://github.com/adorsys/keycloak-config-cli/compare/v5.3.0...v5.3.1
[5.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.2.2...v5.3.0
[5.2.2]: https://github.com/adorsys/keycloak-config-cli/compare/v5.2.1...v5.2.2
[5.2.1]: https://github.com/adorsys/keycloak-config-cli/compare/v5.2.0...v5.2.1
[5.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.1.0...v5.2.0
[5.1.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.0.0...v5.1.0
[5.0.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.9.0...v5.0.0
[4.9.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.8.1...v4.9.0
[4.8.1]: https://github.com/adorsys/keycloak-config-cli/compare/v4.8.0...v4.8.1
[4.8.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.7.0...v4.8.0
[4.7.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.6.1...v4.7.0
[4.6.1]: https://github.com/adorsys/keycloak-config-cli/compare/v4.6.0...v4.6.1
[4.6.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.5.0...v4.6.0
[4.5.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.4.0...v4.5.0
[4.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.3.0...v4.4.0
[4.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.2.0...v4.3.0
[4.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.1.0...v4.2.0
[4.1.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.0.1...v4.1.0
[4.0.1]: https://github.com/adorsys/keycloak-config-cli/compare/v4.0.0...v4.0.1
[4.0.0]: https://github.com/adorsys/keycloak-config-cli/compare/v3.4.0...v4.0.0
[3.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v3.3.1...v3.4.0
[3.3.1]: https://github.com/adorsys/keycloak-config-cli/compare/v3.3.0...v3.3.1
[3.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v3.2.0...v3.3.0
[3.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/v3.1.3...v3.2.0
[3.1.3]: https://github.com/adorsys/keycloak-config-cli/compare/v3.1.2...v3.1.3
[3.1.2]: https://github.com/adorsys/keycloak-config-cli/compare/v3.1.1...v3.1.2
[3.1.1]: https://github.com/adorsys/keycloak-config-cli/compare/v3.1.0...v3.1.1
[3.1.0]: https://github.com/adorsys/keycloak-config-cli/compare/v3.0.0...v3.1.0
[3.0.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.6.3...v3.0.0
[2.6.3]: https://github.com/adorsys/keycloak-config-cli/compare/v2.6.2...v2.6.3
[2.6.2]: https://github.com/adorsys/keycloak-config-cli/compare/v2.6.1...v2.6.2
[2.6.1]: https://github.com/adorsys/keycloak-config-cli/compare/v2.6.0...v2.6.1
[2.6.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.5.0...v2.6.0
[2.5.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.4.0...v2.5.0
[2.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.3.0...v2.4.0
[2.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.2.0...v2.3.0
[2.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.1.0...v2.2.0
[2.1.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.0.2...v2.1.0
[2.0.2]: https://github.com/adorsys/keycloak-config-cli/compare/v2.0.1...v2.0.2
[2.0.1]: https://github.com/adorsys/keycloak-config-cli/compare/v2.0.0...v2.0.1
[2.0.0]: https://github.com/adorsys/keycloak-config-cli/compare/v1.4.0...v2.0.0
[1.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v1.3.1...v1.4.0
[1.3.1]: https://github.com/adorsys/keycloak-config-cli/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/v1.1.2...v1.2.0
[1.1.2]: https://github.com/adorsys/keycloak-config-cli/compare/v1.1.1...v1.1.2
[1.1.1]: https://github.com/adorsys/keycloak-config-cli/compare/v1.1.0...v1.1.1
