# Import settings

The CLI option `--import.files.locations` support multiple locations of files. In general, all resource location supported by Springs RessourceLoader and
[PathMatchingResourcePatternResolver](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/core/io/support/PathMatchingResourcePatternResolver.html)
are supported. This includes remote locations and zip files as well.

## Ant-style path patterns.

Part of this mapping code has been kindly borrowed from [Apache Ant](https://ant.apache.org/).

The path patten using the following rules:

* `?` matches one character
* `*` matches zero or more characters
* `**` matches zero or more directories in a path
* `{label:regex}` matches regex pattern

## Examples

| Example                                        | Description                                                                                                                   |
|------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------|
| `realm.json`                                   | realm.json from current work dir                                                                                              |
| `path/*.json`                                  | All files from directory `path` that ends with `.json`                                                                        |
| `path/realm_?.json`                            | All files from directory `path` that with name `realm_*.json`. `*` can be any single character.                               |
| `path/**/a*.json`                              | All files **recursively** from directory `path` that begins with `a` and ends with `.json`                                    |
| `path/{filename:[abc]+}.json`                  | All files from directory `path` that matches regex pattern `[abc]+`.                                                          |
| `https://example.com/realm.json`               | Load file from `https://example.com/realm.json`.                                                                              |
| `https://user:password@example.com/realm.json` | Load file from `https://example.com/realm.json` and authenticate with auth basic. Preemptive authentication is not supported. |
| `zip:file:path/file.zip!/*`                    | All files from zip archive `path/file.zip`                                                                                    |
| `zip:file:path/file.zip!/**/*.yaml`            | All files **recursively** from zip archive `path/file.zip` that ends with `.yaml`                                             |

## When an import fails

All files are read before the first change is made. If one of them cannot be parsed, the CLI exits with `1` and does not
change any realm.

Keycloak has no transaction across Admin API calls. If Keycloak refuses a later step, the CLI stops and exits with `1`,
but everything it wrote before that step stays in Keycloak. For example, clients and roles are imported before groups. If
a group fails, the new clients and roles exist, while the groups, users and later resources are missing.

The [checksum](CONFIGURATION.md) of the file is only stored after the last step. The next run with the same file therefore
does not skip the realm. It updates the resources that already exist and creates the missing ones, so after fixing the
cause you can run the same import again.

If you change the file before the next run, note that the [remote state](MANAGED.md) is also only stored after the last
step. With remote state enabled (the default), the CLI does not know that it created the resources of the failed run. If
they are no longer in the file, they stay in Keycloak and you have to remove them yourself.
