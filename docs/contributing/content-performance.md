---
title: Content Performance
description: Measurement and discoverability standards for keycloak-config-cli documentation and articles.
---

# Content performance

Measure whether the documentation helps Keycloak operators find an accurate
answer and continue to a useful action. Do not optimize for raw traffic alone.

## Measurement prerequisites

Production measurement remains disabled until both of these are configured:

1. a repository variable named `KC_CONFIG_CLI_GOOGLE_ANALYTICS_ID`; and
2. visitor consent through the site's existing consent control.

Never commit a Google Analytics measurement ID to the repository. Search
performance requires a verified Google Search Console URL-prefix property for
`https://adorsys.github.io/keycloak-config-cli/`. Submit the generated
[`sitemap.xml`](https://adorsys.github.io/keycloak-config-cli/sitemap.xml) only
after ownership is verified.

## Metrics that can change a decision

Review these by canonical landing page and, where available, by query:

| Question | Evidence | Decision it supports |
| --- | --- | --- |
| Can the intended audience discover the page? | Search impressions and relevant queries | Improve topic coverage and internal links. |
| Does the search result match the need? | Search clicks and click-through rate | Improve an inaccurate or unclear title and description. |
| Does the article lead to useful documentation? | `article_cta` events grouped by `event_label` | Improve the CTA or the destination guide. |
| Do readers inspect primary evidence? | `source_open` events grouped by `event_label` | Preserve or strengthen source-level references. |
| Which distribution channel sends useful visits? | Session source, medium, and campaign | Continue, revise, or stop a distribution format. |

## Event contract

Events are consent-gated and emit only when the production analytics function
is available:

| Event | Required parameters | Purpose |
| --- | --- | --- |
| `article_view` | `page_path`, `page_title` | Article readership by canonical path |
| `blog_navigation` | `destination_type`, `link_url`, `link_text`, `page_path` | Blog-to-doc, GitHub, Quick Start, and external navigation |
| `quick_start_conversion` | `source_path`, `link_url` | Article-to-Quick-Start conversion |
| `article_cta` | `event_label`, `link_url`, `page_path` | Explicit CTA performance |
| `source_open` | `event_label`, `link_url`, `page_path` | Primary-source inspection |
| `video_start` | `video_label`, `page_path` | Video starts |
| `video_progress` | `video_label`, `video_percent`, `page_path` | 25/50/75 percent progress |
| `video_complete` | `video_label`, `page_path` | Completed videos |

`destination_type` is one of `documentation`, `github`, `quick_start`, or
`external`. Do not derive private or user-identifying values into event names
or parameters.

Google Search Console defines clicks, impressions, click-through rate, and
average position in its
[official performance documentation](https://support.google.com/webmasters/answer/7042828).
Prefer trends in clicks and impressions over isolated position changes, as
recommended in the
[Search Console performance guide](https://support.google.com/webmasters/answer/17010961).

## Campaign URL convention

Use lowercase values consistently because Google Analytics treats campaign
values as case-sensitive. Every distributed website link uses:

```text
utm_source=github|medium
utm_medium=community|referral
utm_campaign=kccli_<yyyy>_<article_slug_with_underscores>
utm_content=<placement>
```

Example for a GitHub Discussion body link:

```text
?utm_source=github&utm_medium=community&utm_campaign=kccli_2026_safe_managed_resource_deletion&utm_content=discussion_body
```

Medium's canonical URL must remain the clean, parameter-free website URL.
Campaign parameters belong only on links that readers click. The parameter
rules follow Google's
[official custom campaign guidance](https://support.google.com/analytics/answer/10917952).

## Review cadence

### Monthly health review

1. Run the documentation source-drift check against current `main`.
2. Run the strict MkDocs build, metadata gate, and link validation;
3. inspect published articles for version claims affected by a new
   keycloak-config-cli or Keycloak release;
4. verify that scheduled drafts still cite immutable kccli sources and exact
   official Keycloak sections; and
5. open a focused documentation change for confirmed drift. Do not silently
   rewrite version-scoped historical claims.

### Thirty-day article review

Compare the first 30 complete days with the next 30 complete days. Record:

- relevant search queries, impressions, clicks, and CTR;
- canonical article visits by source and medium;
- `article_cta` and `source_open` event counts;
- Discussion replies or recurring questions that identify a missing guide;
- the decision taken and the evidence behind it.

Do not interpret absent analytics as zero interest. Until the production
measurement ID and consented data collection are active, use Search Console,
GitHub Discussion feedback, and documentation issues as the available evidence.

## GitHub Pages constraints

The site is served from the `/keycloak-config-cli/` project path rather than a
domain or subdomain root. A project-level `robots.txt` would not control the
`adorsys.github.io` host root, so this repository does not publish a misleading
one. Likewise, Google's preferred-site-name `WebSite` structured data does not
support subdirectory-level site names. These boundaries are documented in
Google's
[robots.txt guide](https://developers.google.com/search/docs/crawling-indexing/robots/intro)
and
[site-name technical guidelines](https://developers.google.com/search/docs/appearance/site-names).

The December 3 baseline contained 91 indexable HTML pages: every page had a
canonical URL, description, and social metadata, while 73 used the generic
site description. Phase 5 replaced that fallback on 11 high-value landing
pages and lowered the CI ceiling to zero, so no indexable page can use the generic
description count. Continue lowering the ceiling as accurate page-specific
descriptions are added. The site also publishes RSS and an automatically
generated sitemap.

The first monthly baseline is published in
[December 2026 content performance](reports/2026-12-content-performance.md).
