---
title: Content Performance Report — December 2026
description: First evidence-based kccli content report, with GitHub and site baselines plus explicit analytics gaps.
---

# Content performance report — December 2026

Report date: December 4, 2026. This is the first baseline report, not a trend
report. Missing Analytics and Search Console data is recorded as unavailable,
never as zero.

## Baseline

| Signal | Value | Evidence |
| --- | ---: | --- |
| Indexable website pages | 118 | Strict local MkDocs build after Phase 9 |
| Generic metadata fallbacks | 0 | `check_site_metadata.py` |
| GitHub stars | 1,233 | GitHub REST API, December 4, 2026 |
| GitHub forks | 216 | GitHub REST API, December 4, 2026 |
| GitHub watchers | 11 | GitHub REST API, December 4, 2026 |
| Open issues and pull requests | 29 | GitHub REST API aggregate field |
| GitHub Discussions | 6 | GitHub Discussions API |
| Discussion comments | 0 | GitHub Discussions API |
| First demo duration | 45 seconds | Local `ffprobe` |
| First demo size | 315,902 bytes | Committed MP4 asset |

The repeatable collection command is:

```bash
scripts/collect_content_metrics.sh /tmp/content-metrics.json
```

## Analytics availability

| Metric | Status | Reason |
| --- | --- | --- |
| Article views and traffic sources | Unavailable | `KC_CONFIG_CLI_GOOGLE_ANALYTICS_ID` is not configured |
| Blog-to-documentation clicks | Instrumented, no production data | Analytics property missing |
| Blog-to-GitHub clicks | Instrumented, no production data | Analytics property missing |
| Quick Start conversions | Instrumented, no production data | Analytics property missing |
| Video starts/progress/completions | Instrumented, no production data | Analytics property missing |
| Search impressions, queries, clicks, CTR | Unavailable | Search Console ownership not verified in available evidence |

The website emits consent-gated `article_view`, `blog_navigation`,
`quick_start_conversion`, `article_cta`, `source_open`, `video_start`,
`video_progress`, and `video_complete` events once a production measurement ID
is configured. Until then, no client event is sent.

## What the baseline supports

- Keep strict metadata and full-link gates: they catch factual navigation drift
  before publication.
- Continue the flagship and comparison distribution packages, but do not infer
  audience preference before referral and CTA data exists.
- Use GitHub stars, forks, and Discussion replies as context, not proof that an
  article helped a reader complete a task.
- Recruit discussion participation with specific technical questions; the
  baseline has six Discussions and no comments.
- Complete maintainer review of the prepared transcript, captions, and
  distribution package; publish the demo to YouTube only after that review,
  then add YouTube retention and referral evidence to the monthly report.

## Editorial adjustment

No topic is removed based on absent analytics. The calendar keeps its prepared
operations and Keycloak feature articles, prioritizes executable fixtures, and
adds explicit prompts for Discussion feedback. The next report must compare a
complete calendar month and preserve “unavailable” for any source that remains
unconfigured.

## Primary references

- [GitHub repository REST endpoint](https://docs.github.com/en/rest/repos/repos#get-a-repository)
- [GitHub Discussions GraphQL API](https://docs.github.com/en/graphql/guides/using-the-graphql-api-for-discussions)
- [Google Analytics event guidance](https://developers.google.com/analytics/devguides/collection/ga4/events)
- [Search Console performance report](https://support.google.com/webmasters/answer/7576553)
