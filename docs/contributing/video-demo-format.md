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
  <source src="../../static/videos/kccli-quick-start-demo.mp4" type="video/mp4">
  <track
    kind="captions"
    src="../../static/videos/kccli-quick-start-demo.vtt"
    srclang="en"
    label="English"
    default>
  Your browser does not support embedded MP4 video.
</video>

### Transcript

**0:00–0:05 — Outcome.** keycloak-config-cli: Keycloak configuration as code
in 45 seconds. A small, repeatable workflow—with verification.

**0:05–0:13 — Review.** Review `realm.yaml` in Git. The example declares the
`customer-portal` realm, `customer-web` client, and `customer-support` role.

**0:13–0:27 — Apply.** Run the pinned
`adorsys/keycloak-config-cli:6.6.0-26.8.1` image with `realm.yaml` mounted
read-only.

**0:27–0:39 — Verify.** Re-run the import and verify independently: the second
import succeeds, the Admin API confirms the realm, client, and role, and a
failed import stops the pipeline.

**0:39–0:45 — Next step.** Copy the verified example from the
[Quick Start](../quick-start.md). Exact versions, reviewable state, and
independent checks.

The captions are stored in the committed
[`kccli-quick-start-demo.vtt`](../static/videos/kccli-quick-start-demo.vtt)
file. The animation summarizes the separately verified Quick Start; it is not
recorded evidence that the commands executed inside the video.

The review-ready YouTube title, description, limitations, links, and social
copy are maintained in
`docs/contributing/distribution/kccli-quick-start-demo.md`. Distribution drafts
are intentionally excluded from the public site until their external channel
gate passes.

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
