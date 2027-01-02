---
title: Test results per Keycloak version
description: Results of the last keycloak-config-cli CI run for each Keycloak version, with the tests that passed, failed or were skipped and why.
---

# Test results per Keycloak version

This page shows one CI run of the `main` branch, for each Keycloak version in the
[tested versions](keycloak-versions.md). The results only apply to the revision
below. They say nothing about other revisions or releases.

<!-- ci-evidence -->

## What the results mean

- **Build** is the result of the whole job: compiling, all tests, and building the JARs and the image. It can also fail
  for a reason that has nothing to do with Keycloak.
- **Integration tests** are the results per test. CI only records them for the versions with a list of required tests
  and accepted skips. For the other versions the page says "not recorded", even if the build passed.

| Result | Meaning |
| --- | --- |
| passed | The job or test ran and succeeded. |
| failed | The job or test ran and did not succeed. |
| expected skip | The test does not run on this version, for the reason in the table. |
| unexpected skip | The test did not run, and nobody has accepted that. |
| not applicable | The test is left out of the build for this version. |
| missing | A result was expected, but there is none. |
| cancelled, not run | The job was stopped or never started. |
| unknown, not recorded | There is no usable result. This is never counted as passed. |

The tests run against a clean Keycloak in a container with its development database. They do not cover other
databases, custom extensions or your own configuration. They are tests of this project, and not an OpenID
certification or a statement about regulatory compliance.

## Reproduce a result

With Java 21 and Docker, check out the CLI revision above and run the build with the two versions from the table, for
example:

```shell
./mvnw clean verify -Dkeycloak.version=26.8.3 -Dkeycloak.client.version=26.0.13
python3 .github/scripts/check_failsafe.py 26.8.3
```

Older versions also need a compatibility profile. The step "Build & Test" in
[`ci.yaml`](https://github.com/adorsys/keycloak-config-cli/blob/main/.github/workflows/ci.yaml)
shows which one, and which source changes come before it.
