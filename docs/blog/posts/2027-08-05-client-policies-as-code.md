---
date: 2027-08-05
slug: client-policies-as-code
authors:
  - kccli-team
categories:
  - Security
tags:
  - Configuration as Code
  - Security
description: >-
  Manage Keycloak client profiles and policies as code without confusing
  omission, an explicit empty model, enforcement conditions, or executors.
draft: true
---

# Manage Keycloak client policies as code

Client policies apply reusable security rules when clients are created,
updated, or used. A policy joins conditions to a client profile; the profile
contains executors. Review all three layers together or the configuration name
can imply protection that the active conditions never enforce.

<!-- more -->

## Use the Keycloak model as the authority

Keycloak documents profiles, executors, policies, conditions, and the events
that trigger them in
[Client Policies](https://www.keycloak.org/docs/latest/server_admin/#_client_policies).
Executor and condition availability can change by Keycloak version, so verify
the official section for the target server rather than copying an old export.

## Define the profile before the policy

```yaml
realm: client-policy-example
enabled: true
clientProfiles:
  profiles:
    - name: secure-confidential-client
      executors:
        - executor: secure-client-authenticator
          configuration:
            autoConfigure: true
clientPolicies:
  policies:
    - name: require-secure-confidential-client
      enabled: true
      conditions:
        - condition: client-access-type
          configuration:
            type:
              - confidential
      profiles:
        - secure-confidential-client
```

This is a structural example, not a recommendation that these executor names
or settings suit every Keycloak version. Compare them with the current upstream
executor reference and the project
[client-policies behavior guide](../../config/client-policies-behavior.md).

## Preserve the distinction between omitted and empty

Starting with the behavior documented for kccli 6.5.1 and later, omitting
`clientProfiles` or `clientPolicies` preserves the corresponding server model;
an explicit empty structure expresses removal. That distinction makes split
realm files safer only when authors do not insert empty placeholders.

Test all three transitions in a disposable realm:

1. create one profile and one enabled policy;
2. import an unrelated file with both sections omitted and verify preservation;
3. import an explicit empty model under an approved deletion test and verify
   the intended removal.

Never run the third step against production without a recovery plan.

## Test enforcement, not just representation

Build one client request that should satisfy the policy and one that should be
rejected or changed by it. Verify the actual client registration, creation, or
update event in scope. Then disable the policy and prove that the result changes
for the expected reason.

The Keycloak Admin REST API exposes client policy configuration through realm
client-policy endpoints in the official
[Realms Admin resource](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_realms_admin).
Use API state assertions alongside behavior tests.

## Review blast radius

For every condition, identify all existing and future clients it can match.
For every executor, identify which client operations it changes. A policy that
matches more clients after an upgrade can break registration or client updates
even when the realm import itself succeeds.

Roll out disabled where practical, test in a representative realm, enable it
through a separate reviewed change, and retain the old client behavior until
application owners have verified compatibility.

## Evidence

- [Keycloak client policies](https://www.keycloak.org/docs/latest/server_admin/#_client_policies)
- [Keycloak Admin REST API: Realms Admin](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_realms_admin)
- [kccli v6.6.0 client-policy fixture, exact lines](https://github.com/adorsys/keycloak-config-cli/blob/v6.6.0/src/test/resources/import-files/client-policies/01_create_realm_with_client_policies.json#L1-L44)
- [Project client-policy behavior guide](../../config/client-policies-behavior.md)
- [Compatibility policy](../../compatibility/overview.md)

## Related reading

- [Multi-file configuration](2027-01-21-multi-file-realm-configuration-patterns.md)
- [Safe deletion](2026-12-17-safe-managed-resource-deletion.md)
- [Upgrade compatibility](2027-02-18-compatibility-testing-before-keycloak-upgrade.md)

[Review client-policy behavior](../../config/client-policies-behavior.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="client_policies_guide" }
[Open Keycloak client-policy docs](https://www.keycloak.org/docs/latest/server_admin/#_client_policies){ .md-button data-analytics-event="source_open" data-analytics-label="client_policies_keycloak" }
