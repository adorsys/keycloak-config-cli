---
title: Content Roadmap
description: Automatically maintained implementation roadmap for the keycloak-config-cli publication program.
---

# Content roadmap

Last updated: December 4, 2026.

## Publishing foundation

- [x] Adopt `YYYY-MM-DD-descriptive-slug.md` filenames.
- [x] Remove demonstration posts.
- [x] Configure authors, tags, categories, archives, feeds, and social cards.
- [x] Add the article template and evidence requirements.
- [x] Add related-reading navigation to every current post.
- [x] Standardize article CTAs and analytics attributes.
- [x] Add consent-aware, environment-configured analytics.
- [x] Write the first evidence-backed technical article.
- [x] Prepare Medium and GitHub Discussions adaptations.
- [x] Establish a rolling publishing calendar.
- [x] Audit existing release posts against tagged changelogs.
- [x] Enforce an exact official Keycloak documentation link and immutable
  tagged or commit-pinned kccli evidence in every article.
- [x] Enforce a distribution package with the exact canonical site URL for
  every article.
- [x] Enforce explicit Medium syndication instructions in every article's
  distribution package.
- [x] Enforce factual LinkedIn copy in every article's distribution package.
- [x] Enforce factual GitHub Discussion copy in every article's distribution
  package.

## Documentation coverage

- [x] Audit the site against current runtime properties and canonical docs.
- [x] Publish a consolidated, source-linked configuration reference.
- [x] Document every supported authentication method and TLS configuration.
- [x] Document file discovery, validation, caching, and parallel import.
- [x] Document normalization, its limitations, and realm migration.
- [x] Document multi-environment configuration and secret injection.
- [x] Document CI/CD, Kubernetes Job, and Helm-hook operating patterns.
- [x] Publish operational guidance and a failure-oriented troubleshooting guide.
- [x] Publish a capability-to-documentation coverage index.
- [x] Add source-aware checks for runtime properties and executable defaults.
- [x] Check the documented compatibility matrix against application CI.
- [x] Parse authoritative JSON and YAML examples during documentation CI.
- [x] Validate internal links, external links, redirects, and fragments.

## Publication operations

- [ ] Obtain the production Google Analytics measurement ID and configure
  `KC_CONFIG_CLI_GOOGLE_ANALYTICS_ID` in the deployment environment.
  The account-connection follow-up is paused at the owner's direction as of
  December 4, 2026; consent-aware instrumentation remains available if the
  owner later chooses to configure it.
- [x] Maintainer technical review of the first article.
- [x] Publish the website article.
- [x] Publish the GitHub Discussion after the website article is live.
- [x] Publish the Medium adaptation with the website URL as its canonical URL.
- [ ] Review the first 30 days of search, CTA, and referral data after
  January 2, 2027.

Items are checked only when the repository change or external publication has
actually happened. Prepared drafts are not marked as externally published.

## Ongoing evidence-backed publication program

### Safe managed-resource deletion — target December 17, 2026

- [x] Audit the existing managed-resource guide against the v6.6.0 contract.
- [x] Remove unsupported managed modes, commands, and state-file claims.
- [x] Prepare `2026-12-17-safe-managed-resource-deletion.md` with immutable
  keycloak-config-cli evidence and exact official Keycloak references.
- [x] Prepare the conventionally named GitHub Discussion adaptation.
- [x] Schedule the guarded website and GitHub Discussion launch for
  December 17, 2026.
- [x] Execute and record the pinned `full`/`no-delete` group transition against
  Keycloak 26.8.1.
- [x] Complete the independent technical and security evidence review recorded
  in [Scheduled Article Review Status](article-review-status.md).
- [ ] Complete maintainer technical review and remove `draft: true`.
- [ ] Publish the canonical website article on December 17, 2026.
- [ ] Verify the production URL and then publish the GitHub Discussion.

### Subsequent scheduled articles

- [x] Prepare `2027-01-07-supplying-secrets-without-committing-them.md` with
  pinned kccli evidence and exact Keycloak, Docker, and Kubernetes references.
- [x] Prepare its conventionally named Medium adaptation.
- [x] Schedule its guarded website and Medium launch for January 7, 2027.
- [x] Complete the independent technical and security evidence review.
- [ ] Complete maintainer and security review for the secrets article.
- [ ] Publish “Supplying secrets without committing them” on January 7, 2027.
- [x] Schedule the guarded January 21, February 4, and February 18 launches.
- [x] Prepare the multi-file article and GitHub Discussion adaptation.
- [x] Prepare the CI-validation article and Medium adaptation.
- [x] Prepare the upgrade-compatibility article and GitHub Discussion
  adaptation.
- [ ] Publish “Multi-file realm configuration patterns” on January 21, 2027.
- [ ] Publish “CI validation for realm configuration” on February 4, 2027.
- [ ] Publish “Compatibility testing before a Keycloak upgrade” on
  February 18, 2027.

## Phase 4 — editorial system

- [x] Create and rank the [article backlog](article-backlog.md) by user value
  and urgency.
- [x] Create the [article brief template](article-brief-template.md).
- [x] Create the [technical-review checklist](technical-review-checklist.md).
- [x] Create the [editorial-review checklist](editorial-review-checklist.md).
- [x] Define the [publication workflow](publication-workflow.md).
- [x] Define the article update and
  [outdated-content policy](article-maintenance-policy.md).
- [x] Define [terminology and writing standards](terminology-style-guide.md).
- [x] Define the canonical and Medium syndication process.
- [x] Define the [social distribution package](distribution-guide.md).
- [x] Create a GitHub issue template for new articles.
- [x] Create the [article-status board](article-status-board.md).

**Status: 13/13 completed.**

## Phase 5 — first flagship series

### Article 1: From ClickOps to GitOps

- [x] Research competing approaches.
- [x] Build and verify the example.
- [x] Write the first draft.
- [x] Complete technical review.
- [x] Complete editorial review.
- [x] Create diagrams and cover image.
- [x] Publish on the kccli website.
- [x] Publish the distribution package.

### Article 2: Production-ready GitHub Actions pipeline

- [x] Design the example repository.
- [x] Implement the workflow.
- [x] Test successful deployment.
- [x] Test failure behavior.
- [x] Document secret handling.
- [x] Write and review the article.
- [x] Publish on the kccli website.
- [x] Publish the distribution package.

### Article 3: Migrating with realm normalization

- [x] Update the existing Medium material.
- [x] Test against currently supported Keycloak versions.
- [x] Document limitations.
- [x] Produce before-and-after examples.
- [x] Write and review the article.
- [x] Publish on the kccli website.
- [x] Publish the distribution package.

**Status: 23/23 completed.**

## Phase 6 — production operations series

- [ ] Publish managed resources versus remote state.
- [ ] Publish safe deletion behavior.
- [ ] Publish secret-safe variable substitution.
- [ ] Publish safe HTTP and realm logging.
- [ ] Publish Kubernetes Job deployment.
- [ ] Publish Helm integration.
- [ ] Publish large-realm performance guidance.
- [ ] Publish import troubleshooting methodology.

**Status: 0/8 completed.**

**Preparation status: 8/8 article and distribution packages prepared.** The
publication checkboxes remain open until each scheduled website deployment is
live and verified.

## Phase 7 — Keycloak feature series

- [ ] Publish Organizations.
- [ ] Publish fine-grained admin permissions V2.
- [ ] Publish authentication flows.
- [ ] Publish identity providers.
- [ ] Publish client policies.
- [ ] Publish composite roles.
- [ ] Publish users, roles, and groups.
- [ ] Publish user profiles.
- [ ] Publish token exchange.
- [ ] Publish JavaScript substitution.
- [ ] Publish partial imports.
- [ ] Publish minimal configurations.

**Status: 0/12 completed.**

**Preparation status: 12/12 article and distribution packages prepared.** Each
article is version-scoped, links to the exact official Keycloak or immutable
kccli contract it relies on, and remains a draft until its human review and
scheduled publication gate pass.

## Phase 8 — trust and authority

- [x] Publish kccli versus kcadm.
- [x] Publish kccli versus Terraform.
- [x] Publish kccli versus native Keycloak imports.
- [x] Explain the compatibility policy.
- [x] Explain the release-testing process.
- [x] Publish an upgrade playbook.
- [x] Establish the security publication policy and publish advisories when
  applicable. No public advisory was applicable on December 4, 2026.
- [x] Create a public roadmap post.
- [x] Publish benchmarks with reproducible methodology.
- [ ] Publish the first real user case study.

**Status: 9/10 completed.** A real user has volunteered and the
[case-study program](case-study-program.md) is now collecting sanitized
evidence. Interest is not publication consent: participant approval, technical
and editorial review, canonical publication, and distribution approval remain
open, so preparation is not misreported as a customer story.

## Phase 9 — distribution system

- [x] Define the LinkedIn publishing format.
- [x] Define contributor amplification guidance.
- [x] Create the Medium publishing structure.
- [x] Import selected website articles into Medium correctly.
- [x] Create the YouTube demo format.
- [x] Record the first short technical demo.
- [x] Create the monthly **kccli Dispatch**.
- [x] Establish the monthly Slack update.
- [x] Create the conference CFP calendar.
- [x] Create a guest-author invitation process.

**Status: 10/10 completed.** The recurring Dispatch preparation run remains
active. The Slack format and workflow are established, but its posting
automation is paused at the owner's direction as of December 4, 2026. Any
future external posting still requires the human evidence/review gate. The
first demo also has source-controlled captions, a transcript, and a prepared
YouTube/social distribution package; the YouTube upload remains subject to its
maintainer review gate.

## Phase 10 — measurement

- [x] Establish the current website baseline and enforce zero generic metadata
  descriptions across 119 indexable pages.
- [ ] Track article views and traffic sources.
- [ ] Track blog-to-documentation clicks.
- [ ] Track blog-to-GitHub clicks.
- [ ] Track Quick Start conversions.
- [x] Track GitHub star and fork changes.
- [x] Track discussion participation.
- [x] Track video performance.
- [x] Produce the first monthly report.
- [x] Review and adjust the editorial plan.

Enabling work already completed includes consent-aware analytics integration,
CTA and evidence event attributes, a generated sitemap, a monthly health audit,
and the [content-performance procedure](content-performance.md). Production
measurement remains blocked until the Analytics identifier and Search Console
property are configured with account evidence.

**Status: 6/10 completed.** Article/referral/CTA tracking is implemented and
consent-gated, but its four production-data checkboxes remain open until a real
Analytics identifier is configured. The account-connection automation is
paused at the owner's direction. The first report records unavailable data as
unavailable rather than fabricating zeros.
