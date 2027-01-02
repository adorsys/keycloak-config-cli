# Development

## Build this project

keycloak-config-cli using [maven](https://maven.apache.org/index.html) to build and test keycloak-config-cli.
In case maven is not installed on your system, the [`mvnw`](https://github.com/takari/maven-wrapper) command will download maven for you.

Further development requirements
- Java Development Kit (JDK)
- Docker Desktop or an alternative replacement (e.g Rancher Desktop)

Before running `mvn verify`, you have to set the JAVA_HOME environment variable to prevent some test failures.

```shell
./mvnw verify

# Windows only
mvnw.cmd verify
```

If your are working with a Docker Desktop replacement, some of the Integrationtests can fail due to internal DNS Lookups (host.docker.internal is not reachable).
In this case the host can be replaced by a property.

```shell script
mvn verify -DJUNIT_LDAP_HOST=an.alternate.host.or.ip
```

## Run integration tests against real keycloak

We are using [TestContainers](https://www.testcontainers.org/) in our integration tests. To run the integration tests a configured docker environment
is required.

```shell script
./mvnw verify

# Windows only
mvnw.cmd verify
```

### Checking the integration test reports

After a full `./mvnw clean verify`, check the Failsafe XML for the same Keycloak
version. The default build targets 26.8.3. For 25.0.1, use the matching server,
admin client and `pre-keycloak26` profile from [CI](../.github/workflows/ci.yaml).

```sh
python3 .github/scripts/check_failsafe.py 26.8.3
python3 -m unittest discover -s .github/scripts
```

The checker reads `target/failsafe-reports/TEST-*.xml`. To inspect a saved run,
pass the reports directory as the second argument. A focused run may be missing
required scenarios. The checker lists test names, outcomes and retries without
printing the XML properties or captured server output.

The two matrix rows marked `CHECK_FAILSAFE` run this check even if Maven fails.
Review the named scenarios in [the policy](../.github/scripts/check_failsafe.py)
when changing either row. A version-specific JUnit skip must appear in the
reports. The passkey and organization tests are required on 26.8.3. On 25.0.1
the `pre-keycloak26` profile excludes both classes at compile time, so the
checker lists their tests as not applicable.

A missing required test, unexpected skip, stale exception, test failure or
invalid report fails the check. An empty suite fails even when other reports
contain tests, unless Failsafe recorded tests in a nested class of that suite.
For temporary exceptions, include the tracking issue and when to remove the
exception. Test the change with the sample reports and a real run before
changing the policy.

### Comparing the JARs and the Docker image

This builds the JARs and the Docker image from your checkout, and runs the same
imports with each of them against a new Keycloak. It needs Java 21 and Docker:

```shell
python3 .github/scripts/packaging_parity.py --build
```

It creates a realm, repeats the import, changes it and tries an invalid file.
After each step it compares the realm, client and groups in Keycloak, and checks
that the IDs stay the same. It also checks that JavaScript substitution works
with the standard JAR and the image, and that the slim JAR refuses it. The image
only gets a local tag, and the containers and network are removed afterwards.

## Run this project

Start a local keycloak on port 8080:

```shell script
docker-compose down --remove-orphans && docker-compose up keycloak
```

before performing following command:

```shell script
java -jar ./target/keycloak-config-cli.jar \
    --keycloak.url=http://localhost:8080 \
    --keycloak.ssl-verify=true \
    --keycloak.user=admin \
    --keycloak.password=admin123 \
    --import.files.locations=./contrib/example-config/moped.json
```

## Perform release

Building releases requires gpg signing.

Example to create and add a key to yout git config on MacOS

```shell script
brew install gnupg
gpg --version
gpg --full-generate-key
# follow instructions
gpg --list-keys
gpg --list-secret-keys --keyid-format=short
# check the 8 digit code eg "ssb   xxxxxxx/E51442F5 2022-01-01 [X]"
git config --global user.signingkey E51442F5
```

Finally add the key to your Github account under Settings -> SSH and GPG keys -> New GPG key

Create release via [maven release plugin](https://maven.apache.org/maven-release/maven-release-plugin/examples/prepare-release.html):

```shell script
./mvnw -Dresume=false release:prepare release:clean
git push --follow-tags
```
