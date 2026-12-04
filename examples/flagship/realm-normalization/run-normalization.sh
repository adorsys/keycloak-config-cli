#!/usr/bin/env bash
set -euo pipefail

example_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
mkdir -p "$example_dir/output"

docker run --rm \
  -v "$example_dir:/work" \
  adorsys/keycloak-config-cli:6.6.0-26.8.1 \
  --run.operation=NORMALIZE \
  --normalization.files.input-locations=/work/before-realm.json \
  --normalization.files.output-directory=/work/output \
  --normalization.output-format=YAML \
  --normalization.fallback-version=26.8.1

test -n "$(find "$example_dir/output" -type f -print -quit)"
normalized="$example_dir/output/normalization-example.yaml"
diff -u "$example_dir/after-normalization.yaml" "$normalized"

# Observed v6.6.0 behavior: the client ID is removed, while the top-level realm
# ID remains and must be removed during the documented human review step.
rg -q 'id: "generated-id-do-not-keep"' "$normalized"
if rg -q 'generated-client-id' "$normalized"; then
  printf 'generated client identifier remained in normalized output\n' >&2
  exit 1
fi

rg -n 'normalization-example|normalized-web|https://normalized.example.com/callback' "$normalized"
printf 'verified normalization output and documented top-level ID review requirement\n'
