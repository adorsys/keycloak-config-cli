#!/usr/bin/env python3
"""Fail when the documentation drifts from keycloak-config-cli source."""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[1]


def git(*args: str) -> str:
    result = subprocess.run(
        ["git", *args], cwd=ROOT, check=True, text=True, capture_output=True
    )
    return result.stdout


def source_file(source_ref: str, path: str) -> str:
    return git("show", f"{source_ref}:{path}")


def kebab(name: str) -> str:
    return re.sub(r"(?<!^)(?=[A-Z])", "-", name).lower()


def class_fields(source: str, class_name: str) -> list[tuple[str, str]]:
    match = re.search(rf"\bclass\s+{re.escape(class_name)}\b[^{{]*{{", source)
    if not match:
        raise ValueError(f"class not found: {class_name}")

    fields: list[tuple[str, str]] = []
    depth = 1
    for line in source[match.end() :].splitlines():
        if depth == 1:
            field = re.search(r"private\s+final\s+(.+?)\s+(\w+)\s*;", line)
            if field:
                fields.append((field.group(1).strip(), field.group(2)))
        depth += line.count("{") - line.count("}")
        if depth <= 0:
            break
    return fields


def source_properties(source_ref: str) -> set[str]:
    definitions = {
        "src/main/java/de/adorsys/keycloak/config/properties/KeycloakConfigProperties.java": {
            "KeycloakConfigProperties": "keycloak",
            "TlsConfig": "keycloak.tls",
            "KeycloakAvailabilityCheck": "keycloak.availability-check",
        },
        "src/main/java/de/adorsys/keycloak/config/properties/ImportConfigProperties.java": {
            "ImportConfigProperties": "import",
            "ImportUsersProperties": "import.users",
            "ImportManagedProperties": "import.managed",
            "ImportFilesProperties": "import.files",
            "ImportVarSubstitutionProperties": "import.var-substitution",
            "ImportBehaviorsProperties": "import.behaviors",
            "ImportCacheProperties": "import.cache",
            "ImportRemoteStateProperties": "import.remote-state",
            "ImportProtectedRolesProperties": "import.protected-roles",
        },
        "src/main/java/de/adorsys/keycloak/config/properties/NormalizationConfigProperties.java": {
            "NormalizationConfigProperties": "normalization",
            "NormalizationFilesProperties": "normalization.files",
        },
        "src/main/java/de/adorsys/keycloak/config/properties/RunConfigProperties.java": {
            "RunConfigProperties": "run",
        },
        "src/main/java/de/adorsys/keycloak/config/properties/OrganizationInvitationProperties.java": {
            "OrganizationInvitationProperties": "organization-invitations",
        },
        "src/main/java/de/adorsys/keycloak/config/properties/NormalizationKeycloakConfigProperties.java": {
            "NormalizationKeycloakConfigProperties": "normalize",
        },
    }
    object_types = {
        "KeycloakAvailabilityCheck",
        "TlsConfig",
        "ImportFilesProperties",
        "ImportVarSubstitutionProperties",
        "ImportBehaviorsProperties",
        "ImportCacheProperties",
        "ImportManagedProperties",
        "ImportRemoteStateProperties",
        "ImportUsersProperties",
        "ImportProtectedRolesProperties",
        "NormalizationFilesProperties",
    }

    properties: set[str] = set()
    for path, classes in definitions.items():
        source = source_file(source_ref, path)
        for class_name, prefix in classes.items():
            for field_type, field_name in class_fields(source, class_name):
                simple_type = re.sub(r"<.*>", "", field_type).strip()
                if simple_type in object_types:
                    continue
                properties.add(f"{prefix}.{kebab(field_name)}")
    return properties


def application_defaults(source_ref: str) -> dict[str, str]:
    content = source_file(source_ref, "src/main/resources/application.properties")
    prefixes = ("keycloak.", "import.", "normalize.", "normalization.", "run.")
    defaults: dict[str, str] = {}
    for raw_line in content.splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        if key.startswith(prefixes):
            defaults[key] = value
    return defaults


def documented_defaults() -> dict[str, str]:
    path = ROOT / "docs/reference/runtime-defaults.md"
    content = path.read_text(encoding="utf-8")
    match = re.search(
        r"<!-- source-defaults:start -->\s*```properties\n(.*?)\n```\s*<!-- source-defaults:end -->",
        content,
        flags=re.DOTALL,
    )
    if not match:
        raise ValueError(f"source-defaults block not found in {path}")
    defaults: dict[str, str] = {}
    for line in match.group(1).splitlines():
        if not line or line.startswith("#"):
            continue
        key, value = line.split("=", 1)
        defaults[key] = value
    return defaults


def validate_examples(errors: list[str]) -> None:
    paths = [
        ROOT / "docs/quick-start.md",
        ROOT / "docs/docker-helm/kubernetes-deployment.md",
        ROOT / "docs/reference/configuration.md",
        *sorted((ROOT / "docs/guides").glob("*.md")),
        *sorted((ROOT / "docs/use-cases").glob("*.md")),
    ]
    fence = re.compile(r"```(json|yaml)\n(.*?)\n```", flags=re.DOTALL)
    for path in paths:
        content = path.read_text(encoding="utf-8")
        for index, match in enumerate(fence.finditer(content), start=1):
            language, example = match.groups()
            try:
                if language == "json":
                    json.loads(example)
                else:
                    list(yaml.safe_load_all(example))
            except (json.JSONDecodeError, yaml.YAMLError) as exc:
                errors.append(f"{path.relative_to(ROOT)} example {index}: invalid {language}: {exc}")


def validate_article_evidence(errors: list[str]) -> int:
    """Require every article to cite upstream Keycloak and immutable kccli evidence."""
    articles = sorted((ROOT / "docs/blog/posts").glob("*.md"))
    evidence_section = re.compile(
        r"^## Evidence\s*$\n(.*?)(?=^## |\Z)", flags=re.MULTILINE | re.DOTALL
    )
    keycloak_docs = re.compile(
        r"https://www\.keycloak\.org/(?:docs/|docs-api/|server/|securing-apps/|observability/)"
    )
    immutable_kccli = re.compile(
        r"https://github\.com/adorsys/keycloak-config-cli/"
        r"(?:"
        r"(?:blob|tree)/(?:v\d+\.\d+\.\d+(?:[-.][A-Za-z0-9.-]+)?|[0-9a-f]{40})/"
        r"|releases/tag/v\d+\.\d+\.\d+(?:[-.][A-Za-z0-9.-]+)?"
        r")"
    )

    for path in articles:
        content = path.read_text(encoding="utf-8")
        match = evidence_section.search(content)
        relative = path.relative_to(ROOT)
        if not match:
            errors.append(f"{relative}: missing `## Evidence` section")
            continue

        evidence = match.group(1)
        if not keycloak_docs.search(evidence):
            errors.append(
                f"{relative}: evidence must link to exact official Keycloak documentation"
            )
        if not immutable_kccli.search(evidence):
            errors.append(
                f"{relative}: evidence must link to a tagged release/source or full commit in keycloak-config-cli"
            )

    return len(articles)


def validate_distribution_coverage(errors: list[str]) -> int:
    """Require a package and the exact canonical site URL for every article."""
    articles = sorted((ROOT / "docs/blog/posts").glob("*.md"))
    distribution = ROOT / "docs/contributing/distribution"

    dated_route = re.compile(
        r"https://adorsys\.github\.io/keycloak-config-cli/blog/\d{4}/\d{2}/\d{2}/"
    )
    for package in sorted(distribution.glob("*.md")):
        package_content = package.read_text(encoding="utf-8")
        if dated_route.search(package_content):
            errors.append(
                f"{package.relative_to(ROOT)}: contains obsolete dated blog URL"
            )
        if "add after website publication" in package_content.lower():
            errors.append(
                f"{package.relative_to(ROOT)}: replace canonical URL placeholder with the slug-derived URL"
            )

    for article in articles:
        content = article.read_text(encoding="utf-8")
        front_matter = re.match(r"^---\n(.*?)\n---\n", content, flags=re.DOTALL)
        relative = article.relative_to(ROOT)
        if not front_matter:
            errors.append(f"{relative}: missing YAML front matter")
            continue

        metadata = yaml.safe_load(front_matter.group(1)) or {}
        slug = metadata.get("slug")
        if not isinstance(slug, str) or not slug:
            errors.append(f"{relative}: missing front-matter `slug`")
            continue

        packages = sorted(distribution.glob(f"{article.stem}*.md"))
        if not packages:
            errors.append(f"{relative}: missing distribution package")
            continue

        package_text = "\n".join(
            package.read_text(encoding="utf-8") for package in packages
        )
        canonical = f"https://adorsys.github.io/keycloak-config-cli/blog/{slug}/"
        if canonical not in package_text:
            package_names = ", ".join(str(path.relative_to(ROOT)) for path in packages)
            errors.append(
                f"{relative}: distribution package must contain canonical URL "
                f"{canonical} (checked {package_names})"
            )
        if not re.search(
            r"^#{1,3}\s+.*\bMedium\b", package_text, flags=re.MULTILINE | re.IGNORECASE
        ):
            package_names = ", ".join(str(path.relative_to(ROOT)) for path in packages)
            errors.append(
                f"{relative}: distribution package must contain explicit Medium syndication instructions "
                f"(checked {package_names})"
            )
        if not re.search(
            r"^#{1,3}\s+.*\bLinkedIn\b", package_text, flags=re.MULTILINE | re.IGNORECASE
        ):
            package_names = ", ".join(str(path.relative_to(ROOT)) for path in packages)
            errors.append(
                f"{relative}: distribution package must contain explicit LinkedIn copy "
                f"(checked {package_names})"
            )
        if not re.search(
            r"^#{1,3}\s+.*GitHub Discussion", package_text, flags=re.MULTILINE | re.IGNORECASE
        ):
            package_names = ", ".join(str(path.relative_to(ROOT)) for path in packages)
            errors.append(
                f"{relative}: distribution package must contain explicit GitHub Discussion copy "
                f"(checked {package_names})"
            )

    return len(articles)


def validate_canonical_sources(source_ref: str, errors: list[str]) -> int:
    manifest = ROOT / "scripts/source-docs.sha256"
    entries = 0
    for line in manifest.read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        expected, path = line.split(maxsplit=1)
        actual = hashlib.sha256(source_file(source_ref, path).encode()).hexdigest()
        entries += 1
        if actual != expected:
            errors.append(
                f"canonical source changed: {path} "
                f"(expected {expected}, found {actual}); review affected guides and refresh the audit"
            )
    return entries


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source-ref", default="origin/main")
    args = parser.parse_args()

    errors: list[str] = []
    reference_path = ROOT / "docs/reference/configuration.md"
    reference = reference_path.read_text(encoding="utf-8")
    properties = source_properties(args.source_ref)

    for prop in sorted(properties):
        if prop not in reference:
            errors.append(f"{reference_path.relative_to(ROOT)}: missing source property `{prop}`")

    source_defaults = application_defaults(args.source_ref)
    docs_defaults = documented_defaults()
    if source_defaults != docs_defaults:
        for key in sorted(source_defaults.keys() | docs_defaults.keys()):
            if source_defaults.get(key) != docs_defaults.get(key):
                errors.append(
                    f"runtime default drift for {key}: "
                    f"source={source_defaults.get(key)!r}, docs={docs_defaults.get(key)!r}"
                )

    ci = source_file(args.source_ref, ".github/workflows/ci.yaml")
    tested_versions = set(re.findall(r"KEYCLOAK_VERSION:\s*['\"]?([0-9]+(?:\.[0-9]+)+)", ci))
    compatibility = (ROOT / "docs/compatibility/keycloak-versions.md").read_text(encoding="utf-8")
    for version in sorted(tested_versions):
        if version not in compatibility:
            errors.append(f"compatibility matrix: missing tested Keycloak {version}")

    validate_examples(errors)
    article_evidence = validate_article_evidence(errors)
    distribution_packages = validate_distribution_coverage(errors)
    canonical_sources = validate_canonical_sources(args.source_ref, errors)

    authoritative = "\n".join(
        path.read_text(encoding="utf-8")
        for path in [
            ROOT / "docs/quick-start.md",
            ROOT / "docs/reference/configuration.md",
            ROOT / "docs/docker-helm/kubernetes-deployment.md",
            *sorted((ROOT / "docs/guides").glob("*.md")),
            *sorted((ROOT / "docs/use-cases").glob("*.md")),
        ]
    )
    for option in sorted(set(re.findall(r"--((?:keycloak|import|run|normalization|normalize|organization-invitations)\.[a-z0-9.-]+)", authoritative))):
        if option not in properties:
            errors.append(f"documented CLI option has no bound source property: --{option}")

    if errors:
        print("Documentation consistency check failed:", file=sys.stderr)
        for error in errors:
            print(f"- {error}", file=sys.stderr)
        return 1

    source_sha = git("rev-parse", args.source_ref).strip()
    print(
        f"Documentation matches {args.source_ref} ({source_sha[:8]}): "
        f"{len(properties)} properties, {len(source_defaults)} defaults, "
        f"{len(tested_versions)} tested Keycloak versions, "
        f"{canonical_sources} canonical source snapshots, "
        f"{article_evidence} evidence-backed articles, "
        f"{distribution_packages} fully distributed articles "
        f"(canonical package, Medium, LinkedIn, and GitHub Discussion)."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
