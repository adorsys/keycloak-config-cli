---
title: Content Roadmap
description: Automatically maintained implementation roadmap for the keycloak-config-cli publication program.
---

# Content roadmap

Last updated: December 3, 2026.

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

## Phase 5 — discoverability, measurement, and continuous maintenance

- [x] Audit 91 indexable pages for canonical URLs, descriptions, social cards,
  RSS, and sitemap output.
- [x] Replace the generic description on 11 high-value landing pages and add a
  CI ceiling that prevents metadata regression.
- [x] Define decision-focused search, CTA, evidence, and referral metrics.
- [x] Adopt a lowercase UTM convention for GitHub Discussions and Medium.
- [x] Document the GitHub Pages limits for host-root `robots.txt` and
  subdirectory site-name structured data.
- [x] Schedule the monthly documentation and article health audit.
- [x] Respond to the first detected upstream drift by documenting the explicit
  organization-invitation operation and extending property coverage checks.
- [x] Replace the remaining 62 generic page descriptions with accurate,
  page-specific summaries and lower the CI ceiling to zero.
- [ ] Configure the production Google Analytics measurement ID without
  committing it to the repository.
- [ ] Verify a Search Console URL-prefix property and submit the generated
  sitemap.
- [ ] Run the first complete 30-day performance review after January 2, 2027.
- [ ] Use the first evidence review to revise the next publishing quarter.
