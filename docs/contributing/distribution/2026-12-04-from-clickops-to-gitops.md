---
description: Channel-ready distribution copy for From ClickOps to GitOps for Keycloak realms.
---

# Distribution package: From ClickOps to GitOps

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/2026/12/04/from-clickops-to-gitops/`

## GitHub Discussion

**Title:** Where should the ownership boundary sit when moving Keycloak to GitOps?

We published a tested migration path from Admin Console changes to reviewed
realm YAML. The example uses keycloak-config-cli 6.6.0 with Keycloak 26.8.1,
runs the same import twice, and verifies the realm, client, role, and group.

The difficult part was not YAML. It was deciding which resources Git owns, how
emergency console changes return to Git, and which deletion modes are safe.

Which Keycloak resources does your team deliberately leave outside Git—and
why? Read the canonical article: `https://adorsys.github.io/keycloak-config-cli/blog/2026/12/04/from-clickops-to-gitops/?utm_source=github&utm_medium=discussion&utm_campaign=flagship_gitops`

## Medium adaptation

**Title:** From ClickOps to GitOps for Keycloak realms

Use the canonical article body, preserve every evidence link and limitation,
and set Medium's canonical URL to the clean canonical URL above. Add this note:

> Originally published in the keycloak-config-cli documentation. The runnable
> example and validation record are maintained with the project.

## LinkedIn

Unreviewed Keycloak console changes are fast—until nobody can explain why
production differs.

We tested a small migration from ClickOps to GitOps with keycloak-config-cli
6.6.0 and Keycloak 26.8.1:

- make reviewed YAML the normal source of desired state;
- run the same pinned import twice;
- verify exact resources, not only a zero exit code;
- decide deletion and emergency-change ownership before rollout.

The Admin Console still matters for investigation. The change is which path is
authoritative. How does your team handle emergency console edits?

`https://adorsys.github.io/keycloak-config-cli/blog/2026/12/04/from-clickops-to-gitops/?utm_source=linkedin&utm_medium=social&utm_campaign=flagship_gitops`

## Slack

New tested guide: move a Keycloak realm from console-only changes to reviewed
YAML with keycloak-config-cli. The 6.6.0/26.8.1 example verifies a realm,
client, role, and group across two imports and documents the deletion boundary.
What resource does your team intentionally keep outside Git?
`https://adorsys.github.io/keycloak-config-cli/blog/2026/12/04/from-clickops-to-gitops/?utm_source=slack&utm_medium=community&utm_campaign=flagship_gitops`

## Contributor variants

- **Technical lesson:** Idempotency needs a second import plus resource-level assertions, not a successful first exit.
- **Risk avoided:** Decide remote-state and per-family deletion modes before adopting an existing realm.
- **Result achieved:** A runnable realm now passes the same client, role, and group checks on two consecutive imports.

## 90-second demo

1. Show the four-resource `realm.yaml`.
2. Run `run-example.sh` and point out the first verification.
3. Show the second import in the script.
4. Point to the second identical verification.
5. End on the GitOps flow diagram and the ownership question.
