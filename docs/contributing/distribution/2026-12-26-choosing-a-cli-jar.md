# Choosing a CLI JAR

Canonical URL for the reviewed article

`https://adorsys.github.io/keycloak-config-cli/blog/choosing-a-cli-jar/`

Use the copies below only after the published page resolves. Check the status
of the packaging PR again before announcing a release.

## Medium

Use the clean canonical URL above. Lead with the 22 Netty libraries found in
the original 26.8.3 build. Keep the two reductions separate and retain the
distinction between the target and the Keycloak server used for the imports.
Include the environment lookup and the script evaluation failure.

## GitHub Discussion

In [#1901](https://github.com/adorsys/keycloak-config-cli/discussions/1901),
ask people who run the JAR directly whether they need JavaScript expressions
or only environment variables. Link to the packaging PR and the measured
builds in the [guide](../../blog/posts/2026-12-26-choosing-a-cli-jar.md).
Append `?utm_source=github&utm_medium=discussion&utm_campaign=choosing_a_cli_jar`
to the canonical URL when posting.

## LinkedIn

Why were we shipping native libraries for three operating systems in a Keycloak
configuration tool? We opened the executable and found 22 Netty JARs in a build
targeting Keycloak 26.8.3. Keeping those test dependencies out saved 20.81 MiB.
A second build without GraalJS still resolved environment variables. Here is
how we checked the archives and verified the imported realms.

Append `?utm_source=linkedin&utm_medium=social&utm_campaign=choosing_a_cli_jar`
to the canonical URL when posting.

## Slack

If you run keycloak-config-cli as a JAR, would you use a smaller build without
JavaScript? The [walkthrough](../../blog/posts/2026-12-26-choosing-a-cli-jar.md)
shows which substitutions still work and how to test them on a disposable realm.

Append `?utm_source=slack&utm_medium=community&utm_campaign=choosing_a_cli_jar`
to the canonical URL when posting.

## Contributor notes

- Packaging a test dependency can cost more than the dependency list suggests.
  Inspect the executable itself.
- Check whether your deployment enables script evaluation before switching JARs.
- The slim build measured 29.68 MiB in this comparison. Sizes may vary with
  the Keycloak version.

## Short demo

Show the two filenames and run the archive inspection commands. Compare the
library lists. Import the environment example into a disposable realm and
read the display name back. Repeat the import and compare the realm ID. End
with the error from enabling JavaScript on the slim build and the successful
calculation with the standard build. Keep credentials and tokens off screen.
