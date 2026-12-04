---
title: Publishing Calendar
description: Rolling publication calendar for keycloak-config-cli articles and distribution.
---

# Publishing calendar

The website is the canonical source. GitHub Discussions follows the website,
and Medium follows with the canonical URL configured to point back to the
website article.

| Target date | Canonical website article | Evidence owner | Distribution | Status |
| --- | --- | --- | --- | --- |
| 2026-12-03 | Startup import vs keycloak-config-cli | Maintainer reviewer | Website | Published |
| 2026-12-03 | Startup import vs keycloak-config-cli | Community owner | GitHub Discussion | Published |
| 2026-12-03 | Startup import vs keycloak-config-cli | Editorial owner | Medium | Published |
| 2026-12-04 | From ClickOps to GitOps | Editorial owner | Website + package | Published |
| 2026-12-04 | Production-ready GitHub Actions pipeline | Editorial owner | Website + package | Published |
| 2026-12-04 | Migrating realms with normalization | Editorial owner | Website + package | Published |
| 2026-12-04 | kccli versus kcadm | Editorial owner | Website + package | Published |
| 2026-12-04 | kccli versus Terraform | Editorial owner | Website + package | Published |
| 2026-12-04 | Reproducible kccli benchmark | Performance reviewer | Website + package | Published |
| 2026-12-04 | kccli Dispatch — December 2026 | Editorial owner | Website + package | Published |
| 2026-12-17 | Safe managed-resource deletion | Maintainer reviewer | Website + Discussion | Prepared and scheduled |
| 2027-01-07 | Supplying secrets without committing them | Security reviewer | Website + Medium | Prepared and scheduled |
| 2027-01-21 | Multi-file realm configuration patterns | Maintainer reviewer | Website + Discussion | Prepared and scheduled |
| 2027-02-04 | CI validation for realm configuration | Maintainer reviewer | Website + Medium | Prepared and scheduled |
| 2027-02-18 | Compatibility testing before a Keycloak upgrade | Maintainer reviewer | Website + Discussion | Prepared and scheduled |
| 2027-03-04 | Managed resources versus remote state | Maintainer reviewer | Website + package | Prepared and scheduled |
| 2027-03-18 | Safe HTTP and realm logging | Security reviewer | Website + package | Prepared and scheduled |
| 2027-04-01 | keycloak-config-cli Kubernetes Job | Maintainer reviewer | Website + package | Prepared and scheduled |
| 2027-04-15 | keycloak-config-cli Helm integration | Maintainer reviewer | Website + package | Prepared and scheduled |
| 2027-05-06 | Large-realm performance | Performance reviewer | Website + package | Prepared and scheduled |
| 2027-05-20 | Import troubleshooting methodology | Maintainer reviewer | Website + package | Prepared and scheduled |
| 2027-06-03 | Keycloak organizations as code | Maintainer reviewer | Website + package | Prepared; review required |
| 2027-06-17 | Fine-grained admin permissions V2 | Security reviewer | Website + package | Prepared; review required |
| 2027-07-01 | Authentication flows as code | Security reviewer | Website + package | Prepared; review required |
| 2027-07-15 | Identity providers as code | Security reviewer | Website + package | Prepared; review required |
| 2027-08-05 | Client policies as code | Security reviewer | Website + package | Prepared; review required |
| 2027-08-19 | Composite roles as code | Maintainer reviewer | Website + package | Prepared; review required |
| 2027-09-02 | Users, roles, and groups as code | Maintainer reviewer | Website + package | Prepared; review required |
| 2027-09-16 | User profiles as code | Maintainer reviewer | Website + package | Prepared; review required |
| 2027-10-07 | Token exchange as code | Security reviewer | Website + package | Prepared; review required |
| 2027-10-21 | JavaScript substitution safely | Security reviewer | Website + package | Prepared; review required |
| 2027-11-04 | Partial realm imports | Maintainer reviewer | Website + package | Prepared; review required |
| 2027-11-18 | Minimal Keycloak configurations | Maintainer reviewer | Website + package | Prepared; review required |

## Recurring cadence

- First Thursday: production tutorial or operational guide.
- Third Thursday: focused use case, compatibility note, or community story.
- Release day: factual release note derived only from the tagged changelog and
  release artifacts.
- Monthly: review broken external links, outdated version statements, and
  articles affected by Keycloak or keycloak-config-cli releases, following the
  [content-performance procedure](content-performance.md). The automated audit
  runs at 09:00 Africa/Douala on the first day of each month.
- Quarterly: review topic performance and change the calendar based on useful
  search, CTA, and referral evidence—not vanity traffic alone.

## Publication gate

Do not publish a scheduled article until its evidence links, version scope,
commands, deletion implications, and security notes pass the definition of done
in [Writing Articles](writing-articles.md).
