# Variable substitution

keycloak-config-cli supports variable substitution of config files. This could be enabled by `import.var-substitution.enabled=true` (**disabled by default**).

Variables exposed by spring boot (through configtree or [external configuration](https://docs.spring.io/spring-boot/docs/2.5.0/reference/htmlsingle/#features.external-config.typesafe-configuration-properties.relaxed-binding.environment-variables)) can be accessed by `$(property.name)`.

In additional, the string substitution support multiple prefixes for different approaches

```
Base64 Decoder:        $(base64Decoder:SGVsbG9Xb3JsZCE=)
Base64 Encoder:        $(base64Encoder:HelloWorld!)
Java Constant:         $(const:java.awt.event.KeyEvent.VK_ESCAPE)
Date:                  $(date:yyyy-MM-dd)
DNS:                   $(dns:address|apache.org)
Environment Variable:  $(env:USERNAME)
File Content:          $(file:UTF-8:src/test/resources/document.properties)
Java:                  $(java:version)
Localhost:             $(localhost:canonical-name)
Properties File:       $(properties:src/test/resources/document.properties::mykey)
Resource Bundle:       $(resourceBundle:org.example.testResourceBundleLookup:mykey)
JavaScript Evaluation:   $${javascript: 3 + 4}
System Property:       $(sys:user.dir)
URL Decoder:           $(urlDecoder:Hello%20World%21)
URL Encoder:           $(urlEncoder:Hello World!)
URL Content (HTTP):    $(url:UTF-8:http://www.apache.org)
URL Content (HTTPS):   $(url:UTF-8:https://www.apache.org)
URL Content (File):    $(url:UTF-8:file:///$(sys:user.dir)/src/test/resources/document.properties)
XML XPath:             $(xml:src/test/resources/document.xml:/root/path/to/node)
```

to replace the values with java system properties or environment variables. Recursive variable replacement like `$(file:UTF-8:$(env:KEYCLOAK_PASSWORD_FILE))` is enabled by default if `import.var-substitution.enabled` is set to `true`.

## Multiline file substitution in YAML

For `.yaml` and `.yml` imports, keycloak-config-cli parses the YAML first and then applies substitution recursively to string keys and values. This keeps multiline file content intact when a lookup is used inside a YAML block scalar:

```yaml
realm: example
components:
  org.keycloak.keys.KeyProvider:
    - name: imported-rsa-key
      providerId: rsa
      config:
        privateKey:
          - |-
            $(file:UTF-8:/run/secrets/example-private-key.pem)
```

The value read from the file, including its embedded newlines, becomes the `privateKey` value. The source file controls whether the substituted value ends with a newline; the YAML block indicator does not trim the file content after substitution.

If a substituted YAML string starts with `{` or `[`, keycloak-config-cli attempts to read it as an object or array. Other substituted strings remain strings. For non-YAML resources, substitution still runs on the complete document before it is parsed.

This matters when you keep the same configuration in both formats. A multiline file can be used as it is in YAML. In a JSON file, the value becomes part of the JSON text, so line breaks, quotes and backslashes in it must already be escaped:

| Format | Import file | Content of the included file |
| --- | --- | --- |
| YAML | `description: $(file:UTF-8:notice.txt)` | `First line` and `Second "line"` on two lines |
| JSON | `"description": "$(file:UTF-8:notice.json.txt)"` | `First line\nSecond \"line\"` on one line |

The import does not report line breaks that are not escaped. Each one is read as a space, which breaks values such as PEM keys.

Use the `!string` YAML tag when a field expects text that contains JSON or YAML syntax. The lookup still runs, and its result stays a string. Untagged substitutions still support structured fields such as `redirectUris`.

```yaml
realm: example
clients:
  - clientId: example
    attributes:
      jwks.string: !string '$(env:EXAMPLE_JWKS)'
    redirectUris: '$(env:CLIENT_REDIRECT_URIS)'
```

Do not commit private keys or other secrets to the configuration repository. Mount them at runtime and reference the mounted path instead.

## Including YAML list items from a file

A file substitution that stands on its own line in a YAML file can add list items to a list, for example environment-specific authentication flows next to shared ones:

```yaml
realm: demo
authenticationFlows:
  $(file:UTF-8:config/fragments/flows-$(env:STAGE).yml)
  - alias: shared-flow
    providerId: basic-flow
    topLevel: true
    builtIn: false
    authenticationExecutions: []
```

```yaml
# config/fragments/flows-dev.yml
- alias: dev-only-flow
  providerId: basic-flow
  topLevel: true
  builtIn: false
  authenticationExecutions: []
```

The file is included into the document before it is parsed when the substitution is the only content of its line, is not inside a block scalar (`|` or `>`), and the file content is a YAML sequence (its first line that is not blank or a comment starts with `- `). The included lines are re-indented to the column of the substitution, so the file can use any indentation. All other substitutions are applied to the parsed values as described above.

## JavaScript Evaluation

keycloak-config-cli supports an explicit JavaScript evaluation phase. This is an opt-in feature and can be enabled by `import.var-substitution.script-evaluation-enabled=true`.

Syntax: `$${javascript: ... }`

Example:

```json
{
  "realm": "$${javascript: 'realm-' + (env.APP_ENV || 'default').toLowerCase()}",
  "enabled": "$${javascript: env.APP_ENV === 'INT'}",
  "sessionTimeout": "$${javascript: 2 * 60 * 60}"
}
```

The evaluation is sandboxed and only has access to an `env` object containing all environment variables and system properties. Only JSON-serializable outputs are allowed (string, number, boolean, null, array, object).

The variable substitution is running before the json parser gets executed. This allows json structures or complex values.

## Arrays from environment variables

Environment variables are strings. To substitute an array-valued Keycloak field such as `redirectUris` or `webOrigins`, store a valid JSON array in the environment variable and use the substitution without JSON quotes:

```bash
export CLIENT_REDIRECT_URIS='["http://localhost:3000/api/auth/callback/keycloak","http://localhost:3001/api/auth/callback/keycloak"]'
export CLIENT_WEB_ORIGINS='["http://localhost:3000","http://localhost:3001"]'
```

```json
{
  "clients": [
    {
      "clientId": "demo-client",
      "redirectUris": $(env:CLIENT_REDIRECT_URIS),
      "webOrigins": $(env:CLIENT_WEB_ORIGINS)
    }
  ]
}
```

A comma-separated value such as `http://localhost:3000,http://localhost:3001` is one string, not a JSON array. If the value must remain comma-separated, enable JavaScript evaluation and split it before JSON parsing:

```json
{
  "clients": [
    {
      "clientId": "demo-client",
      "redirectUris": $${javascript: env.CLIENT_REDIRECT_URIS.split(',').map(uri => uri.trim())},
      "webOrigins": $${javascript: env.CLIENT_WEB_ORIGINS.split(',').map(origin => origin.trim())}
    }
  ]
}
```

For the JavaScript form, also enable `import.var-substitution.script-evaluation-enabled=true`. Keep non-string JavaScript results unquoted so keycloak-config-cli can insert the serialized JSON array.

See [javascript-substitution.md](./javascript-substitution.md) for more information.

See [Apache Common `StringSubstitutor` documentation](https://commons.apache.org/proper/commons-text/apidocs/org/apache/commons/text/StringSubstitutor.html) for more information and advanced usage.

**Note**: Since variable substitution is a part of the keycloak-config-cli, it's done locally. This means, the environment variables need to be available where keycloak-config-cli is executed.

If `import.var-substitution.prefix=${` and `import.var-substitution.suffix=}` (default in keycloak-config-cli 3.x) is set, then keycloak builtin variables like `${role_uma_authorization}` needs to be escaped by `$${role_uma_authorization}`.
