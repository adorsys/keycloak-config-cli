---
title: Scheduled Article Review Status
description: Technical, security, and maintainer review status for scheduled keycloak-config-cli articles.
---

# Scheduled article review status

This record separates evidence checks that can be reproduced from the human
maintainer approval required to publish. A future publication is not marked as
complete before its scheduled date.

## Review completed on December 4, 2026

The five scheduled drafts were checked for:

- immutable keycloak-config-cli v6.6.0 links and version-scoped claims;
- direct official Keycloak documentation links for server and Admin REST API
  behavior;
- exact image tags and locally available image digests where an article names
  them;
- explicit warnings around deletion, credentials, untrusted pull requests,
  backups, and unsupported dry-run assumptions;
- valid internal links, front matter, and strict MkDocs rendering; and
- separation between tested project compatibility and environment-specific
  production guarantees.

The locally available images matched the digests recorded by the managed
deletion validation:

- `adorsys/keycloak-config-cli:6.6.0-26.8.1` —
  `sha256:1fafe0823820981c5d33d0e7682a27a817f4a178ab6933387a5c2fca366f92f2`
- `quay.io/keycloak/keycloak:26.8.1` —
  `sha256:3f3c5f8e03c614774b4bd9173b88391fefa4153bfc010d8012d59ad825377332`

The current official Keycloak import/export guide still documents that realm
exports omit events, persisted sessions, workflow state, and revoked tokens,
and that a consistent export requires stopped nodes. The current official
Docker Compose and Kubernetes documentation still supports the secrets
security statements used in the secrets article.

## Gate status

| Article | Independent technical review | Independent security review | Human maintainer approval | Publication |
| --- | --- | --- | --- | --- |
| Safe managed-resource deletion | Passed | Passed | Required | Scheduled for 2026-12-17 |
| Supplying secrets without committing them | Passed | Passed | Required | Scheduled for 2027-01-07 |
| Multi-file realm configuration patterns | Passed | Not security-specific | Required | Scheduled for 2027-01-21 |
| CI validation for realm configuration | Passed | Passed | Required | Scheduled for 2027-02-04 |
| Compatibility testing before a Keycloak upgrade | Passed | Not security-specific | Required | Scheduled for 2027-02-18 |

## Flagship series published on December 4, 2026

| Article | Executed evidence | Technical review | Editorial review |
| --- | --- | --- | --- |
| From ClickOps to GitOps | Two imports; realm, client, role, and group assertions | Passed | Passed |
| Production-ready GitHub Actions pipeline | Success, repeat, and HTTP 400 failure paths | Passed | Passed |
| Migrating realms with normalization | Exact output comparison plus 11-image matrix | Passed with baseline limitation disclosed | Passed |

The strict site build and metadata gate passed with all three articles. The
shared [flagship validation record](validation/2026-12-04-flagship-series.md)
contains the version scope, observations, and normalization baseline mapping.

## Production operations series prepared on December 4, 2026

| Article | Technical review | Security review | Publication |
| --- | --- | --- | --- |
| Managed resources versus remote state | Passed against v6.6.0 contract and deletion evidence | Passed | Scheduled for 2027-03-04 |
| Safe HTTP and realm logging | Passed against executable log groups | Passed | Scheduled for 2027-03-18 |
| Kubernetes Job deployment | Passed against v6.6.0 template and Kubernetes docs | Passed | Scheduled for 2027-04-01 |
| Helm integration | Passed against v6.6.0 chart templates and Helm hook docs | Passed | Scheduled for 2027-04-15 |
| Large-realm performance | Passed; no universal benchmark claim made | Not security-specific | Scheduled for 2027-05-06 |
| Import troubleshooting methodology | Passed against pinned import and logging contracts | Passed | Scheduled for 2027-05-20 |

These are documentation and claim-scope reviews. They do not claim that every
example was executed in the reader's cluster or topology. Publication
automations must retain `draft: true` and notify the owner if the scheduled
review reminder has not recorded approval.

Review reminders run before each publication date. The publication automation
must leave `draft: true` in place and notify the owner if human approval or any
evidence check is missing.

## Keycloak feature series prepared on December 4, 2026

The twelve feature articles received an editorial source-scope check. That
check confirms that each factual behavior claim points to an official Keycloak
page, immutable kccli v6.6.0 source, or an executed project record. It is not a
substitute for the required human maintainer or security approval.

| Article | Source-scope review | Human gate | Publication |
| --- | --- | --- | --- |
| Keycloak organizations as code | Passed | Maintainer required | 2027-06-03 |
| Fine-grained admin permissions V2 | Passed | Security required | 2027-06-17 |
| Authentication flows as code | Passed | Security required | 2027-07-01 |
| Identity providers as code | Passed | Security required | 2027-07-15 |
| Client policies as code | Passed | Security required | 2027-08-05 |
| Composite roles as code | Passed | Maintainer required | 2027-08-19 |
| Users, roles, and groups as code | Passed | Maintainer required | 2027-09-02 |
| User profiles as code | Passed | Maintainer required | 2027-09-16 |
| Token exchange as code | Passed | Security required | 2027-10-07 |
| JavaScript substitution safely | Passed | Security required | 2027-10-21 |
| Partial realm imports | Passed | Maintainer required | 2027-11-04 |
| Minimal Keycloak configurations | Passed | Maintainer required | 2027-11-18 |

Publication must remain guarded: rerun strict build, metadata, and full link
validation; record the human decision; remove only the selected draft flag;
deploy; verify the canonical HTTP URL; and only then release the distribution
package.

## Primary references

- [Keycloak importing and exporting realms](https://www.keycloak.org/server/importExport)
- [Keycloak Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/)
- [Keycloak Upgrading Guide](https://www.keycloak.org/docs/latest/upgrading/index.html)
- [Docker Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/)
- [Kubernetes Secrets](https://kubernetes.io/docs/concepts/configuration/secret/)
- [keycloak-config-cli v6.6.0 source](https://github.com/adorsys/keycloak-config-cli/tree/v6.6.0)

## Trust and authority material published on December 4, 2026

| Item | Evidence review | Editorial review |
| --- | --- | --- |
| kccli versus kcadm | Official Keycloak Admin CLI and immutable kccli 6.6.0 sources checked | Passed; neutral decision criteria retained |
| kccli versus Terraform | Official provider Registry/repository and immutable kccli sources checked | Passed; no universal winner claimed |
| Reproducible kccli benchmark | Fixture executed; six zero-exit runs; realm independently read; raw CSV and digests recorded | Passed; limitations retained |
| Keycloak upgrade playbook | Official upgrading, release-note, import/export, health, and kccli managed-resource sources checked | Passed |
| Security publication policy | Private reporting and public advisory destinations verified | Passed; no inapplicable advisory invented |
| User case-study program | Consent and evidence gates defined | Preparation only; real participant still required |
