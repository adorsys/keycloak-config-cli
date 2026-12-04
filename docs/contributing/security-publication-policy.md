---
title: Security Publication Policy
description: Rules for reporting, validating, coordinating, and publishing keycloak-config-cli security advisories.
---

# Security publication policy

Security advisories are published only for a validated issue that affects a
supported project artifact. The project must not create a placeholder advisory
or imply a vulnerability merely to satisfy an editorial calendar.

## Private intake

Report suspected vulnerabilities through the repository's
[private security reporting page](https://github.com/adorsys/keycloak-config-cli/security/advisories/new).
Do not open a public issue with exploit details, credentials, private realm
configuration, or customer data.

## Validation record

Maintainers record privately:

- affected component and supported versions;
- reproducible preconditions and impact;
- whether Keycloak, a dependency, deployment configuration, or kccli owns the
  defect;
- fixed versions or mitigations;
- regression tests and artifact checksums; and
- coordinated disclosure requirements.

Unverified reports remain private investigations, not public claims.

## Advisory contents

When applicable, publish a GitHub Security Advisory containing affected and
fixed versions, severity rationale, impact, safe mitigation, upgrade path,
credits, and primary references. Release notes and website material link to
the advisory as the canonical security record; they do not duplicate exploit
details that would increase risk.

## Distribution and maintenance

After the fixed artifacts are available, notify the project release channels,
update affected documentation, and verify that all links resolve. If facts
change, update the canonical advisory and add a dated correction. Never edit an
old blog post so that its historical version scope becomes ambiguous.

The public advisory list is the repository's
[Security Advisories page](https://github.com/adorsys/keycloak-config-cli/security/advisories).
An empty list means no public advisory is currently applicable; it is not a
claim that the software can never contain vulnerabilities.
