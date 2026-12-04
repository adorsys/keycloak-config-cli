---
title: Writing Articles
description: Editorial and technical requirements for keycloak-config-cli articles.
---

# Writing Articles

The keycloak-config-cli blog publishes release notes, tutorials, security
guidance, production practices, and community stories about managing Keycloak
configuration as code.

## Editorial scope

An article belongs on this blog when keycloak-config-cli is essential to the
problem or solution. General Keycloak tutorials should be published elsewhere
unless they demonstrate how to define, review, validate, apply, migrate, test,
or maintain the relevant configuration with keycloak-config-cli.

## Create a post

Create a Markdown file under `docs/blog/posts` using the publication date and
a lowercase, hyphen-separated descriptive slug:

```text
docs/blog/posts/YYYY-MM-DD-descriptive-slug.md
```

For example:

```text
docs/blog/posts/2026-03-12-keycloak-config-cli-6-5-0-released.md
```

Do not use generic names such as `post.md`, `article-1.md`, or nested
`descriptive-slug/index.md` directories. A post may use a directory only when
it must colocate several post-specific images; even then, the directory must
start with the full publication date.

Start from this template:

```markdown
---
date:
  created: YYYY-MM-DD
  updated: YYYY-MM-DD
authors:
  - github-username
categories:
  - Tutorials
tags:
  - Configuration as Code
  - GitOps
description: A specific summary of the problem and result in 150-160 characters.
draft: true
---

# Outcome-oriented article title

State the reader's problem, the result, and the tested version scope.

<!-- more -->

## Prerequisites

- keycloak-config-cli version
- Keycloak version
- Required tools

## Implementation

Provide reproducible, pinned commands and configuration.

## Verification

Show how to prove the result, including expected output.

## Limitations and security considerations

State unsupported behavior, destructive effects, and secret-handling concerns.

## Next steps

Link to the relevant documentation, example, release, or discussion.
```

Remove `updated` until an article receives a substantive revision. Set
`draft: false` or remove the property when the article is ready to publish.

## Authors, categories, and tags

Add authors to `docs/blog/.authors.yml`. Use one primary category:

- `Releases`
- `Tutorials`
- `Security`
- `Community`

Tags describe the technical subject and must be selected from `tags_allowed`
in `mkdocs.yml`. Add a new allowed tag only when it will be useful across
multiple articles.

## Technical definition of done

Use the dedicated [Technical Review Checklist](technical-review-checklist.md)
and record its evidence. The summary below remains the minimum definition of
done.

Before publication, verify that the article:

- names the tested keycloak-config-cli and Keycloak versions;
- uses pinned versions in production-oriented commands;
- provides a reproducible example and expected result;
- explains deletion, state-management, and security implications;
- states known limitations without hiding them;
- links to the relevant documentation, issue, release, or example;
- cites Keycloak behavior with a direct official Keycloak documentation URL
  to the narrowest available section anchor;
- cites keycloak-config-cli behavior with an immutable release tag or commit
  and exact GitHub line range whenever possible;
- distinguishes documentation review from commands that were executed during
  article validation;
- contains no compatibility, performance, security, or feature claim that the
  cited source does not support;
- contains one clear next action;
- includes a `Related reading` section with at least two relevant links;
- gives every CTA a stable `data-analytics-event` and
  `data-analytics-label` value;
- passes `mkdocs build --strict`.

## Evidence and credibility policy

Use primary sources. For Keycloak behavior, prefer the official server guides,
Admin REST API reference, release notes, or the Keycloak source repository.
Link directly to the section being discussed, for example:

```markdown
[Keycloak startup-import behavior](https://www.keycloak.org/server/importExport#_importing_a_realm_during_startup)
```

For keycloak-config-cli, pin links to a release tag or commit and include an
exact line range:

```markdown
[v6.5.1 README lines 26–30](https://github.com/adorsys/keycloak-config-cli/blob/v6.5.1/README.md#L26-L30)
```

Do not use search-result snippets, AI-generated summaries, mutable `main`
links, or another blog as the sole evidence for a technical claim. If a claim
cannot be verified, remove it or label it explicitly as an untested proposal.

## Standard article ending

End each article with:

1. A `Related reading` section containing two or three contextual links.
2. One primary CTA to the most useful next technical step.
3. An optional secondary CTA to the pinned release, example, or discussion.

Track CTA clicks with stable attributes:

```markdown
[Read the guide](../../config/managed-resource.md){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="article_slug_managed_resources" }
```

The website only loads Google Analytics when
`KC_CONFIG_CLI_GOOGLE_ANALYTICS_ID` is set during the build and the visitor has
consented. Never commit an analytics property directly to the repository.

Distribution links must follow the lowercase campaign convention in
[Content Performance](content-performance.md). Keep Medium's canonical URL
parameter-free; add campaign parameters only to links that readers click.

## Review and maintenance

At least one maintainer must validate technical claims and commands. Complete
the [Editorial Review Checklist](editorial-review-checklist.md) before
publication. Review an article after a related keycloak-config-cli or Keycloak
behavior change and follow the [Article Maintenance Policy](article-maintenance-policy.md)
for warnings, replacements, and retirement.
