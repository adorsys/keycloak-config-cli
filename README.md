[![CI](https://github.com/adorsys/keycloak-config-cli/actions/workflows/ci.yaml/badge.svg)](https://github.com/adorsys/keycloak-config-cli/actions/workflows/ci.yaml?query=branch%3Amain)
[![GitHub release (latest SemVer)](https://img.shields.io/github/v/release/adorsys/keycloak-config-cli?logo=github&sort=semver)](https://github.com/adorsys/keycloak-config-cli/releases/latest)
[![GitHub All Releases](https://img.shields.io/github/downloads/adorsys/keycloak-config-cli/total?logo=github)](https://github.com/adorsys/keycloak-config-cli/releases)
[![Docker Pulls](https://img.shields.io/docker/pulls/adorsys/keycloak-config-cli?logo=docker)](https://hub.docker.com/r/adorsys/keycloak-config-cli)
[![codecov](https://codecov.io/gh/adorsys/keycloak-config-cli/branch/main/graph/badge.svg)](https://codecov.io/gh/adorsys/keycloak-config-cli)
[![GitHub license](https://img.shields.io/github/license/adorsys/keycloak-config-cli)](https://github.com/adorsys/keycloak-config-cli/blob/main/LICENSE.txt)

# Table of Contents

- [Quick start](#quick-start)
- [Help and community](#help-and-community)
- [Config Files](#config-files)
- [Compatibility with Keycloak](#compatibility-with-keycloak)
- [Documentation](#documentation)
- [Commercial Support](#commercial-support)

# keycloak-config-cli

keycloak-config-cli provides declarative, idempotent configuration for Keycloak via the Admin API, version-controlled and CI/CD-ready, covering realms, clients, roles, flows, identity providers, and more.

It is a Keycloak utility to ensure the desired configuration state for a realm based on a JSON/YAML file. The format of the JSON/YAML file is based on the Keycloak realm export format. Store and manage configuration files in Git just like normal code. A Keycloak restart isn't required to apply the configuration.


## Help and community

- Documentation: see [Documentation](#documentation) and [DOCUMENTATION.md](DOCUMENTATION.md)
- Report an issue: https://github.com/adorsys/keycloak-config-cli/issues
- Security vulnerability? Please follow `SECURITY.md`
- Code of Conduct: `CODE_OF_CONDUCT.md`
- Questions and help: Join [#keycloak-config-cli](https://cloud-native.slack.com/archives/C09SPL5G3MY) on Slack for design discussions and questions. Create an account at https://slack.cncf.io/.

## Quick start

Using Docker:

```bash
docker run --rm \
  -e KEYCLOAK_URL="http://localhost:8080" \
  -e KEYCLOAK_USER=admin \
  -e KEYCLOAK_PASSWORD=admin123 \
  -e IMPORT_FILES_LOCATIONS='/config/*' \
  -v "$PWD/contrib/example-config":/config \
  adorsys/keycloak-config-cli:latest
```

### Choosing a JAR

The standard JAR includes [JavaScript substitution](docs/javascript-substitution.md).
If you only use regular imports or lookups such as `$(env:NAME)`, you can use the smaller
`keycloak-config-cli-slim.jar`. Both JARs use the same command line. The Docker image uses the standard JAR.

Run `./mvnw clean package` to build both JARs in `target/`. When downloading a release, choose
`keycloak-config-cli-<keycloak-version>.jar` or `keycloak-config-cli-<keycloak-version>-slim.jar`
and adjust the filename below.

```bash
java -jar ./target/keycloak-config-cli.jar \
  --keycloak.url=http://localhost:8080 \
  --keycloak.user=admin \
  --keycloak.password=admin123 \
  --import.files.locations=./contrib/example-config/moped.json
```

# Config files

The config files are based on the keycloak export files. You can use them to re-import your settings. But keep your files as small as possible. Remove all UUIDs and all stuff which is default set by keycloak.

[moped.json](./contrib/example-config/moped.json) is a full working example file you can consider. Other examples are located in the [test resources](./src/test/resources/import-files).

# Compatibility with keycloak

Every release of keycloak-config-cli is built and tested against the following Keycloak versions
(see the build matrix in [`.github/workflows/ci.yaml`](.github/workflows/ci.yaml)):

| Keycloak major | Tested versions                                | Default |
|----------------|------------------------------------------------|---------|
| 26             | 26.0.5, 26.1.0, 26.5.5, 26.6.2, 26.7.4, 26.8.3 | 26.8.3  |
| 25             | 25.0.1                                         |         |
| 24             | 24.0.5                                         |         |
| 23             | 23.0.7                                         |         |
| 22             | 22.0.4                                         |         |
| 21             | 21.1.2                                         |         |

There are some exceptions:

- keycloak-config-cli will try the keep an extended support for [RH-SSO](https://access.redhat.com/articles/2342881)
- keycloak-config-cli will cut the support if keycloak introduces some breaking changes

A Docker image is published for each tested version, see [Docker](docs/DOCKER.md).

# Documentation

- [Supported features](docs/FEATURES.md): every resource type keycloak-config-cli imports, and the release that added it
- [Use cases](docs/use-cases/README.md): common scenarios with small, copyable configuration examples
- [Configuration](docs/CONFIGURATION.md): Keycloak, import and Spring Boot options, configuration through files, and logging
- [Authentication](docs/AUTHENTICATION.md): client-secret and signed JWT client authentication, including Kubernetes service account tokens
- [Import files](docs/IMPORT.md): file locations, Ant-style path patterns, and remote or zipped files
- [Variable substitution](docs/VARIABLE_SUBSTITUTION.md): lookups, multiline values and YAML list includes in YAML files, JavaScript evaluation, and arrays from environment variables
- [JavaScript substitution](docs/javascript-substitution.md): JavaScript evaluation in config files
- [Dry-run plans](docs/DRY_RUN.md): previewing the creates, updates and deletes of a realm import without applying them
- [Import report](docs/IMPORT_REPORT.md): writing a JSON file that lists what an import created, updated and deleted, also when it failed
- [Managed resources](docs/MANAGED.md): how keycloak-config-cli tracks resources and when it deletes them
- [Organization groups](docs/ORGANIZATION_GROUPS.md): groups of an organization, their members and sub-groups, on Keycloak 26.6+
- [Organization invitations](docs/ORGANIZATION_INVITATIONS.md): sending organization invitations as a separate operation, outside the realm import
- [Realm normalization](docs/NORMALIZE.md): turning a full realm export into a minimal config file
- [Skip server info](docs/SKIP_SERVER_INFO.md): importing without access to `/admin/serverinfo`, for example when logging in to a realm other than `master`
- [JSON schema](docs/SCHEMA_USAGE.md): validating config files in the IDE and in CI with the import schema
- [Red Hat SSO](docs/RHSSO.md): building keycloak-config-cli against Red Hat SSO
- [Docker and Helm](docs/DOCKER.md): Docker images, tags, and the Helm chart
- [Development](docs/DEVELOPMENT.md): build, tests, running locally, and releases

# Commercial support

Checkout https://adorsys.com/en/products/keycloak-config-cli/ for commercial support.
