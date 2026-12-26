---
date: 2026-12-26
slug: choosing-a-cli-jar
authors:
  - kccli-team
categories:
  - Tutorials
tags:
  - Configuration as Code
  - CI/CD
  - Keycloak 26
description: >-
  Choose between the standard and slim keycloak-config-cli JARs, inspect their contents and test a realm import with environment variables or JavaScript.
draft: false
---

# Which keycloak-config-cli JAR do I need?

If your realm file reads a name from `$(env:TEST_REALM_NAME)`, the slim JAR can do that.
If it calculates a value with `$${javascript: 7 * 60}`, use the standard JAR.
The difference is whether you need a JavaScript engine.

Both choices come from [the packaging proposal](https://github.com/Motouom/keycloak-config-cli/tree/4a42ead9c062c4424428085811358fcabf3aeae4)
for keycloak-config-cli 6.6.1-SNAPSHOT. A release that lists only one JAR for
your Keycloak version still uses the existing filename. You can try the proposed
build from source today.

<!-- more -->

## Where did the extra size come from?

[Discussion #1901](https://github.com/adorsys/keycloak-config-cli/discussions/1901)
started with a question about the size of the download. Opening the executable
JAR revealed two separate costs.

GraalJS evaluates JavaScript expressions. Switching the feature off at runtime
leaves the engine in the archive. The slim build leaves it out when packaging.

The other surprise was finding Linux, macOS and Windows binaries in the same
download. We traced them to Netty dependencies resolved with runtime scope
through MockServer, which we use in tests. The proposed build excludes Netty
when Spring Boot packages each executable. The tests still have their dependencies.

We built the same Keycloak target (26.8.3) each time and measured the files on disk.

| Build | Size | Netty JARs | JavaScript support |
| --- | ---: | ---: | --- |
| Before the change | 117.54 MiB | 22 | Yes |
| Standard | 96.73 MiB | 0 | Yes |
| Slim | 29.68 MiB | 0 | No |

That first 20.81 MiB comes off either way. The next 67.05 MiB depends on
whether you need JavaScript. The Docker image continues to use the standard JAR.
These measurements describe the download. They say nothing about startup time
or memory use.

## Build and inspect both JARs

Use Git and JDK 21 with `JAVA_HOME` set. These Bash commands check out
the tested revision and build both files. Use a fresh directory.

```bash
git clone https://github.com/Motouom/keycloak-config-cli.git
cd keycloak-config-cli
git checkout --detach 4a42ead9c062c4424428085811358fcabf3aeae4
./mvnw -DskipTests clean package
wc -c target/keycloak-config-cli{,-slim}.jar
```

To check the actual contents, list the nested libraries in each file.

```bash
for file in target/keycloak-config-cli{,-slim}.jar
do
  echo "$file"
  jar tf "$file" | grep -E '^BOOT-INF/lib/(netty-|js-language-|polyglot-)' || true
done
```

Look for `js-language-` and `polyglot-` under the standard filename only.
Neither listing should contain `netty-`. The build also checks both archives
during `./mvnw verify`, which requires Docker for the integration suite.

## Try an environment lookup

Use a disposable Keycloak server and a new realm. An import writes to Keycloak.
The packaging choice leaves the existing remote state and deletion rules in
place. Do not reuse a production realm for this test.

Set `KEYCLOAK_URL`, `KEYCLOAK_USER` and `KEYCLOAK_PASSWORD` in your test
environment. Keep credentials out of the realm file and your shell history.
Save the following as `realm.json`.

```json
{
  "realm": "packaging-slim-env",
  "enabled": true,
  "displayName": "$(env:TEST_REALM_NAME)",
  "accessTokenLifespan": 420
}
```

```bash
export TEST_REALM_NAME='smoke from env'
java -jar target/keycloak-config-cli-slim.jar \
  --import.files.locations=./realm.json \
  --import.var-substitution.enabled=true \
  --import.var-substitution.script-evaluation-enabled=false
```

Read the realm back with the [Keycloak Admin REST API](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_get_adminrealmsrealm)
using an authenticated admin client. For `GET /admin/realms/packaging-slim-env`,
check that `displayName` is `smoke from env` and `accessTokenLifespan` is
`420`. Record the realm ID, repeat the import and compare all three values.

## What if I need JavaScript?

In a fresh copy of the example, change the realm name to `packaging-standard-js`
and replace the number `420` with the string `"$${javascript: 7 * 60}"`.
Save it as `realm-js.json`. Only enable evaluation for configuration you trust.

```bash
java -jar target/keycloak-config-cli.jar \
  --import.files.locations=./realm-js.json \
  --import.var-substitution.enabled=true \
  --import.var-substitution.script-evaluation-enabled=true
```

The resulting lifespan should again be the number `420`. If you turn on
script evaluation with the slim JAR, the CLI stops with
`JavaScript evaluation requires the standard JAR.` This check runs even if
the file has no expressions. Use the standard JAR if you need them. Otherwise,
leave script evaluation disabled and keep ordinary substitution enabled.

## Evidence

On December 26, 2026, we tested the two 26.8.3 builds against a disposable
Keycloak 26.8.1 server. Each JAR imported the environment example twice in
its own realm. We also imported the JavaScript example twice with the standard
JAR. The [realm ID and settings](https://www.keycloak.org/docs-api/latest/rest-api/index.html#_get_adminrealmsrealm)
stayed the same on each repeat. With a fresh name and script evaluation enabled,
the slim JAR exited with code 1 and the realm did not exist afterwards.

We ran these imports with environment variables for the connection and checked
the returned realm data programmatically. The test harness limited the Java
heap and CPU count. We also ran the archive inspection commands above.

- [Original MockServer test dependency](https://github.com/adorsys/keycloak-config-cli/blob/77c105fa8fd407c3dc9446f01f2477d6d0ad7874/pom.xml#L468-L473) and [Netty investigation](https://github.com/adorsys/keycloak-config-cli/issues/1903)
- [Packaging rules](https://github.com/Motouom/keycloak-config-cli/blob/4a42ead9c062c4424428085811358fcabf3aeae4/pom.xml#L794-L845) and [archive tests](https://github.com/Motouom/keycloak-config-cli/blob/4a42ead9c062c4424428085811358fcabf3aeae4/src/test/java/de/adorsys/keycloak/config/PackagedJarIT.java#L34-L66)
- [Script evaluation check](https://github.com/Motouom/keycloak-config-cli/blob/4a42ead9c062c4424428085811358fcabf3aeae4/src/main/java/de/adorsys/keycloak/config/provider/KeycloakImportProvider.java#L97-L107) and [Docker image entry point](https://github.com/adorsys/keycloak-config-cli/blob/77c105fa8fd407c3dc9446f01f2477d6d0ad7874/Dockerfile#L28-L36)

## Related reading

- [Variable substitution and JavaScript examples](https://github.com/Motouom/keycloak-config-cli/blob/4a42ead9c062c4424428085811358fcabf3aeae4/docs/javascript-substitution.md#L16-L55)
- [How the CLI manages existing resources](https://github.com/adorsys/keycloak-config-cli/blob/77c105fa8fd407c3dc9446f01f2477d6d0ad7874/docs/MANAGED.md)

[Share what you found in your JAR](https://github.com/adorsys/keycloak-config-cli/discussions/1901){ .md-button .md-button--primary data-analytics-event="article_cta" data-analytics-label="choosing_a_cli_jar_discussion" }
