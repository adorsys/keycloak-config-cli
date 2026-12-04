---
description: Normalize a Keycloak realm export into a smaller configuration-as-code file based on version defaults.
---

# Normalize a Keycloak realm export

Normalization helps convert a full Keycloak export into a smaller file suitable
for configuration as code. It compares the export with a bundled baseline for a
Keycloak version and retains values that differ from the defaults.

## 1. Export the realm

Use Keycloak's offline export procedure so the input is consistent. Keycloak
requires all nodes to be stopped for the `kc.sh export` command and warns that
the CLI export is not designed to run on the same machine as a running server.
Follow the exact upstream steps in
[Exporting a realm to a directory](https://www.keycloak.org/server/importExport#_exporting_a_specific_realm).

## 2. Run normalization

```bash
java -jar keycloak-config-cli.jar \
  --run.operation=NORMALIZE \
  --normalization.files.input-locations=./export/myrealm-realm.json \
  --normalization.files.output-directory=./normalized \
  --normalization.output-format=YAML
```

Normalization is local and does not need a Keycloak URL. `IMPORT` remains the
default operation; the two valid values are defined by
[`RunConfigProperties.Operation`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/java/de/adorsys/keycloak/config/properties/RunConfigProperties.java#L27-L43).

If the export's Keycloak version has no bundled baseline, set
`normalization.fallback-version` deliberately. Available baselines are part of
the JAR under
[`src/main/resources/baseline`](https://github.com/adorsys/keycloak-config-cli/tree/16ac25d601bea7da6710d068db19f0b8dd8b25cb/src/main/resources/baseline).

## 3. Review what normalization cannot cover

Normalization is a migration aid, not an automatic production-ready result.
The canonical limitation list states that users are not considered and that
components are not fully normalized, which can omit LDAP federation and key
provider configuration. Review
[`docs/NORMALIZE.md`](https://github.com/adorsys/keycloak-config-cli/blob/16ac25d601bea7da6710d068db19f0b8dd8b25cb/docs/NORMALIZE.md#L46-L51)
for the version you are running.

Before committing output:

1. Remove generated identifiers that are not stable configuration intent.
2. Remove users, credentials, keys, and secrets unless deliberately managed.
3. Compare components, authentication flows, and identity providers with the
   source realm.
4. Validate against the bundled schema.
5. Apply to an empty test realm, inspect it, and apply a second time.

## 4. Move into managed operation

Start with conservative `no-delete` modes for resources also changed manually.
Once ownership is explicit and the normalized configuration is verified, move
selected resource types to `full`. Read [Managed resources](../config/managed-resource.md)
before enabling deletion.

This staged process separates three risks: export completeness, normalization
loss, and reconciliation ownership.
