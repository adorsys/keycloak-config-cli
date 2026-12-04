---
title: Technical Review Checklist
description: Reproducible technical publication gate for keycloak-config-cli articles.
---

# Technical review checklist

- [ ] Version scope is explicit and uses immutable image tags or digests.
- [ ] Every kccli claim cites a release tag or commit with an exact line range.
- [ ] Every Keycloak claim cites the narrowest official documentation section.
- [ ] Commands were executed in an isolated environment or labeled unexecuted.
- [ ] Success assertions inspect resulting Keycloak state, not only exit codes.
- [ ] At least one relevant failure path was tested and recorded.
- [ ] A repeated import was checked for unintended changes.
- [ ] Deletion and remote-state boundaries are stated.
- [ ] Secrets never appear in committed examples, logs, or command arguments.
- [ ] Compatibility claims do not exceed the project test matrix.
- [ ] Limitations, extensions, and environment assumptions are explicit.
- [ ] Internal and external links pass CI.
- [ ] `mkdocs build --strict` passes.
- [ ] The reviewer records versions, inputs, results, and date.

Human maintainer approval is required after these reproducible checks pass.
