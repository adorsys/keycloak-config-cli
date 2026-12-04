---
title: Technical Video Demo Format
description: Reproducible format, evidence gate, accessibility rules, and publishing package for short kccli technical demos.
---

# Technical video demo format

Short kccli demos must show one reproducible outcome in 45–180 seconds. A video
is distribution, not the canonical technical contract; its description links
to the versioned website guide and executable fixture.

## Required structure

1. **Outcome, 0–10 seconds:** state exactly what will exist or be verified.
2. **Inputs, 10–30 seconds:** show the conventional file name, pinned kccli
   image, Keycloak version, and secret boundary.
3. **Execution:** use legible commands without jump cuts that hide errors.
4. **Independent verification:** query the Admin API, run protocol behavior, or
   use another suitable assertion path.
5. **Limit and next step:** state what was not tested and link the canonical
   guide or fixture.

## Production requirements

- 16:9, at least 1280×720, H.264 MP4 for the master;
- no credentials, tokens, internal hosts, customer names, or personal data;
- captions and a reviewed transcript before YouTube publication;
- commands in the description, or a link to an immutable fixture;
- exact kccli and Keycloak versions in the description;
- no unqualified security, compatibility, or performance claim; and
- thumbnail and title that describe the result rather than promise hype.

## Review gate

Run the example from a clean environment, review every visible terminal frame,
verify links, and have a maintainer approve the title, description, captions,
and thumbnail. The distribution package contains YouTube title/description,
website embed, LinkedIn copy, Slack copy, and a GitHub Discussion question.

## First demo

The first 45-second silent-caption demo is
[kccli Quick Start](../static/videos/kccli-quick-start-demo.mp4).
It was rendered from the committed
[`render_first_demo.sh`](https://github.com/adorsys/keycloak-config-cli/blob/b8783c7d3101e63cc5326620078fa6851757d30c/scripts/render_first_demo.sh)
source so text, timing, and versions are reviewable. It points viewers to the
verified Quick Start rather than claiming the animation itself executed kccli.

<video controls preload="metadata" width="100%" data-analytics-label="kccli_quick_start_demo">
  <source src="../static/videos/kccli-quick-start-demo.mp4" type="video/mp4">
  Your browser does not support embedded MP4 video.
</video>

## YouTube description template

```text
Outcome: <one verified result>

kccli: <version and image>
Keycloak: <version>
Canonical guide: <website URL>
Executable fixture: <immutable URL>

Verification shown: <assertions>
Not covered: <limits>

#keycloak #gitops #iam
```
