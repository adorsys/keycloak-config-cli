"""MkDocs hooks for metadata on virtual pages created by the blog plugin."""

from __future__ import annotations


VIRTUAL_PAGE_DESCRIPTIONS = {
    "blog/archive/2025/": "keycloak-config-cli release notes and technical articles published in 2025.",
    "blog/archive/2026/": "keycloak-config-cli release notes and technical articles published in 2026.",
    "blog/author/kccli-team/": "Articles and release notes written by the keycloak-config-cli team.",
    "blog/category/releases/": "keycloak-config-cli release announcements with version-specific changes and evidence.",
    "blog/category/security/": "Security guidance for handling credentials and operating keycloak-config-cli safely.",
    "blog/category/tutorials/": "Practical tutorials for managing Keycloak configuration with keycloak-config-cli.",
}


def on_page_context(context, page, config, nav):
    """Add page-specific descriptions to generated archive and taxonomy pages."""
    # Paginated author and archive pages share their first page's description.
    url, separator, number = page.url.rstrip("/").rpartition("/page/")
    key = f"{url}/" if separator and number.isdecimal() else page.url
    description = VIRTUAL_PAGE_DESCRIPTIONS.get(key)
    if description:
        page.meta["description"] = description
    return context
