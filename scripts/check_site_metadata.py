#!/usr/bin/env python3
"""Validate discoverability metadata in a built MkDocs site."""

from __future__ import annotations

import argparse
from collections import Counter
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urlsplit


class MetadataParser(HTMLParser):
    def __init__(self) -> None:
        super().__init__()
        self.canonical: str | None = None
        self.description: str | None = None
        self.og_title: str | None = None
        self.og_description: str | None = None
        self.media_sources: list[tuple[str, str]] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        values = dict(attrs)
        if tag in {"source", "track"} and values.get("src"):
            self.media_sources.append((tag, values["src"]))
        if tag == "link" and values.get("rel") == "canonical":
            self.canonical = values.get("href")
        if tag != "meta":
            return
        if values.get("name") == "description":
            self.description = values.get("content")
        if values.get("property") == "og:title":
            self.og_title = values.get("content")
        if values.get("property") == "og:description":
            self.og_description = values.get("content")


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser()
    parser.add_argument("site_dir", type=Path)
    parser.add_argument("--site-description", required=True)
    parser.add_argument("--max-fallback-descriptions", type=int, required=True)
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    errors: list[str] = []
    canonicals: list[str] = []
    fallback_pages: list[Path] = []
    checked_media_sources = 0
    pages = sorted(args.site_dir.rglob("*.html"))
    site_root = args.site_dir.resolve()

    for page in pages:
        if page.name == "404.html":
            continue
        parser = MetadataParser()
        parser.feed(page.read_text(encoding="utf-8"))
        fields = {
            "canonical URL": parser.canonical,
            "meta description": parser.description,
            "Open Graph title": parser.og_title,
            "Open Graph description": parser.og_description,
        }
        for label, value in fields.items():
            if not value:
                errors.append(f"{page}: missing {label}")
        if parser.canonical:
            canonicals.append(parser.canonical)
        if parser.description == args.site_description:
            fallback_pages.append(page)
        for tag, source in parser.media_sources:
            parsed = urlsplit(source)
            if parsed.scheme or parsed.netloc or parsed.path.startswith("/"):
                continue
            checked_media_sources += 1
            target = (page.parent / unquote(parsed.path)).resolve()
            try:
                target.relative_to(site_root)
            except ValueError:
                errors.append(f"{page}: {tag} source escapes site directory: {source}")
                continue
            if not target.is_file():
                errors.append(f"{page}: missing local {tag} source: {source}")

    duplicates = [url for url, count in Counter(canonicals).items() if count > 1]
    for url in duplicates:
        errors.append(f"duplicate canonical URL: {url}")

    if len(fallback_pages) > args.max_fallback_descriptions:
        errors.append(
            "generic site description used by "
            f"{len(fallback_pages)} pages; maximum is "
            f"{args.max_fallback_descriptions}"
        )

    if errors:
        print("Site metadata validation failed:")
        for error in errors:
            print(f"- {error}")
        return 1

    print(
        f"Site metadata valid: {len(pages) - 1} indexable pages, "
        f"{len(fallback_pages)} using the tracked fallback description ceiling, "
        f"{checked_media_sources} local media sources resolved."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
