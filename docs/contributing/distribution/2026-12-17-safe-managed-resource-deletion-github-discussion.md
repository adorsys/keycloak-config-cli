# GitHub Discussion adaptation: How do you prevent unintended deletion?

Publication state: prepared; publish after the canonical website article is
live on December 17, 2026.

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/safe-managed-resource-deletion/`

Category: General.

## Draft

Removing a group, client, role, or another managed item from configuration can
be a deletion request. Two keycloak-config-cli controls define the boundary:

- `import.managed.<resource>=no-delete` prevents deletion for that resource
  family.
- `import.remote-state.enabled=true` limits purging to resources the CLI
  previously created and tracked.

Both statements are pinned to the v6.6.0 contract:

- [Managed modes, lines 65–71](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L65-L71)
- [Remote-state behavior, lines 72–74](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/docs/MANAGED.md#L72-L74)
- [Executable defaults, lines 40–66](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/main/resources/application.properties#L40-L66)

The safe rollout is to pin versions, begin with `no-delete`, reproduce one
intentional removal outside production, verify dependencies, and use a tested
database backup procedure. Keycloak warns that a realm export is not a complete
backup because it omits persisted sessions and other state:
[official import/export warning](https://www.keycloak.org/server/importExport).

Our pinned group test also exposed an ownership boundary worth preserving in
the short version: `no-delete` kept the omitted group, and merely changing the
already-empty import to `full` did not retroactively delete it. Deletion was
verified only after the group was re-established under `full` and then removed
from the next `full` import. Test the exact transition you intend to use; do not
infer retroactive cleanup from the mode name.

The full guide and production gate will use the clean canonical URL above only
after the website article is live.

Which resource families do you keep on `no-delete`, and what evidence do you
require before enabling full management?

## Medium adaptation

After the canonical website article is live and its maintainer review passes,
import the complete article into Medium and configure the clean canonical URL
above. Preserve the keycloak-config-cli 6.6.0 and Keycloak 26.8.1 scope, the
non-retroactive group-transition observation, the exact managed and
remote-state source links, and Keycloak's official export limitations. Do not
turn the executed group transition into a guarantee for another resource
family, topology, or version.

## LinkedIn

Removing a resource from declarative Keycloak configuration can become a real
Admin API deletion. The safe question is not only “did the process exit
successfully?” but “which resource family was eligible, which object was
tracked, and what depended on it?”

This guide separates keycloak-config-cli 6.6.0 `no-delete` modes from the
remote-state boundary, records an executed group transition against Keycloak
26.8.1, and links to Keycloak's official export limitations. The observed group
sequence is deliberately scoped to those versions and is not generalized to
other resource families or deployments.

Publish only after the canonical guide and maintainer review are live:
`https://adorsys.github.io/keycloak-config-cli/blog/safe-managed-resource-deletion/`

#Keycloak #GitOps #ConfigurationAsCode

## GitHub publication checklist

- [ ] Maintainer technical review is complete.
- [ ] Website article is live.
- [ ] Website link resolves successfully.
- [ ] Website link uses the documented GitHub Discussion campaign parameters.
- [ ] Discussion claims still match the canonical article.
- [ ] Publish in the correct repository discussion category.
- [ ] Record the published URL in this file and the roadmap.
