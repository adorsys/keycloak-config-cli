---
description: Channel-ready distribution copy for the realm normalization migration article.
---

# Distribution package: migrating realms with normalization

Canonical URL: `https://adorsys.github.io/keycloak-config-cli/blog/2026/12/04/migrating-realms-with-normalization/`

## GitHub Discussion

**Title:** Which fields do you always remove from a normalized realm export?

We ran kccli 6.6.0 normalization against a controlled Keycloak 26.8.1 fixture
and compared the output byte-for-byte. It removed a generated client ID but
retained the top-level realm ID—an important reminder that normalization still
needs human review.

Which environment-specific fields have surprised you during a realm
migration? <https://adorsys.github.io/keycloak-config-cli/blog/2026/12/04/migrating-realms-with-normalization/?utm_source=github&utm_medium=discussion&utm_campaign=flagship_normalization>

## Medium adaptation

Import the canonical article and preserve the observed top-level realm-ID
limitation prominently. Set the clean canonical URL above in Medium. Do not
describe normalized output as production-ready without review and import tests.

## LinkedIn

Normalization reduces Keycloak export noise. It does not know your production
intent.

Our executable kccli 6.6.0 fixture found that:

- generated client IDs were removed;
- the top-level realm ID remained;
- empty generated collections still needed review;
- the reviewed YAML must still be imported and behavior-tested.

Which realm-export field do you never carry between environments?
<https://adorsys.github.io/keycloak-config-cli/blog/2026/12/04/migrating-realms-with-normalization/?utm_source=linkedin&utm_medium=social&utm_campaign=flagship_normalization>

## Slack

New migration guide with before, normalized, and human-reviewed realm files.
The kccli 6.6.0 test caught a limitation: the top-level realm ID remained even
though the client ID was removed. What field should our next fixture cover?
<https://adorsys.github.io/keycloak-config-cli/blog/2026/12/04/migrating-realms-with-normalization/?utm_source=slack&utm_medium=community&utm_campaign=flagship_normalization>

## Contributor variants

- **Technical lesson:** Pin `normalization.fallback-version`; the transform depends on the Keycloak model.
- **Risk avoided:** Review IDs, secrets, URLs, storage providers, and deletion semantics before import.
- **Result achieved:** A byte-for-byte fixture records actual normalized output instead of assuming what the tool removes.

## 90-second demo

1. Show the noisy JSON input and its generated client ID.
2. Run `run-normalization.sh`.
3. Compare normalized output with the reviewed YAML.
4. Highlight that the client ID disappeared but realm ID remained.
5. End with the migration-test checklist.
