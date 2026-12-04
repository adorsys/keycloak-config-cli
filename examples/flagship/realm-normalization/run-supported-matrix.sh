#!/usr/bin/env bash
set -euo pipefail

example_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# image-version:embedded-normalization-baseline. Release 6.6.0 does not embed
# exact baselines for every Keycloak version in the compatibility matrix.
entries=(
  21.1.2:21.1.2
  22.0.4:22.0.5
  23.0.7:22.0.5
  24.0.5:22.0.5
  25.0.1:25.0.5
  26.0.5:26.0.5
  26.1.0:26.1.0
  26.5.5:26.5.5
  26.6.2:26.5.7
  26.7.4:26.7.4
  26.8.1:26.8.1
)

for entry in "${entries[@]}"; do
  version="${entry%%:*}"
  baseline="${entry##*:}"
  output_dir="$example_dir/.matrix-output/$version"
  mkdir -p "$output_dir"
  if ! docker run --rm \
    -v "$example_dir/before-realm.json:/work/before-realm.json:ro" \
    -v "$output_dir:/work/output" \
    "adorsys/keycloak-config-cli:6.6.0-$version" \
    --run.operation=NORMALIZE \
    --normalization.files.input-locations=/work/before-realm.json \
    --normalization.files.output-directory=/work/output \
    --normalization.output-format=YAML \
    --normalization.fallback-version="$baseline" \
    >"$output_dir/run.log" 2>&1; then
    cat "$output_dir/run.log" >&2
    exit 1
  fi

  normalized="$output_dir/normalization-example.yaml"
  test -s "$normalized"
  rg -q 'realm: "normalization-example"' "$normalized"
  rg -q 'clientId: "normalized-web"' "$normalized"
  if rg -q 'generated-client-id' "$normalized"; then
    printf 'generated client identifier remained for Keycloak %s\n' "$version" >&2
    exit 1
  fi
  printf 'verified image=%s baseline=%s\n' "$version" "$baseline"
done
