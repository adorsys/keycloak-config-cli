"""Show the results of one CI run on the documentation site. No third-party dependencies.

`python scripts/ci_evidence.py` reads the last completed CI run of a push to main from GitHub and writes the allowed
fields to data/ci-evidence.json. When anything fails, the file stays as it is, with the date of its own run. MkDocs uses
this file as a hook, and only reads the JSON file to build the page.
"""

from __future__ import annotations

import html
import json
import os
import re
import sys
import urllib.request
from collections import Counter, defaultdict
from datetime import datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
EVIDENCE = ROOT / "data/ci-evidence.json"
REPOSITORY = "adorsys/keycloak-config-cli"
WORKFLOW = ".github/workflows/ci.yaml"
PAGE = "compatibility/test-results.md"
MARKER = "<!-- ci-evidence -->"
STALE_AFTER = timedelta(days=30)

VERSION = re.compile(r"[0-9]+(?:\.[0-9]+)+")
BUILD_RESULTS = {"success": "passed", "failure": "failed", "timed_out": "failed", "cancelled": "cancelled", "skipped": "not run"}
# what .github/scripts/check_failsafe.py prints -> what the page calls it
TEST_RESULTS = {
    "pass": "passed", "failure": "failed", "error": "failed", "expected-skip": "expected skip",
    "unexpected-skip": "unexpected skip", "not-applicable": "not applicable", "missing": "missing",
}
OTHER_LINES = {"retries", "stale-exception", "invalid-report"}


class EvidenceError(Exception):
    pass


# --- collect ---------------------------------------------------------------------------------------------------------

def github(path: str, raw: bool = False) -> bytes:
    request = urllib.request.Request(
        f"https://api.github.com/repos/{REPOSITORY}/{path}",
        headers={"Accept": f"application/vnd.github.{'raw' if raw else 'json'}"})
    if os.environ.get("GITHUB_TOKEN"):
        # logs redirect to another host, and the token must not go there
        request.add_unredirected_header("Authorization", f"Bearer {os.environ['GITHUB_TOKEN']}")
    with urllib.request.urlopen(request, timeout=60) as response:
        return response.read()


def matrix(workflow: str) -> list[dict]:
    """The Keycloak versions that the workflow is supposed to test."""
    rows = []
    for entry in re.split(r"^\s+- (?=\w+: )", workflow.partition("matrix:")[2].partition("steps:")[0], flags=re.M)[1:]:
        values = dict(re.findall(r"^\s*(\w+):\s*['\"]?([^'\"\s]+)", entry, flags=re.M))
        if "KEYCLOAK_VERSION" in values:
            rows.append({"keycloak": values["KEYCLOAK_VERSION"], "admin_client": values.get("KEYCLOAK_CLIENT_VERSION"),
                         "checked": values.get("CHECK_FAILSAFE") == "true"})
    if not rows or not all(VERSION.fullmatch(row["keycloak"]) for row in rows):
        raise EvidenceError("no Keycloak versions found in the CI matrix")
    return rows


def parse_checks(log: str, version: str) -> dict | None:
    """Results per test from the output of check_failsafe.py. None when the output is missing or incomplete."""
    counts, suites, others, summary = Counter(), Counter(), [], None
    for line in log.splitlines():
        line = re.sub(r"^\S+Z ", "", line).strip()
        if not line.startswith(f"{version} "):
            continue
        if re.fullmatch(rf"{re.escape(version)}(?: [a-z-]+=\d+)+", line):
            summary = {key: int(value) for key, value in re.findall(r"([a-z-]+)=(\d+)", line)}
            continue
        match = re.fullmatch(r"\S+ ([a-z-]+) ([\w.$]+)#([\w$]+)\S*(?: (.*))?", line)
        if not match or match[1] not in TEST_RESULTS:
            continue
        status, suite, method, detail = match.groups()
        counts[status] += 1
        # the outer class without its package, such as ImportRolesIT
        suite = suite.rpartition(".")[2].partition("$")[0]
        if status == "pass":
            suites[suite] += 1
        else:
            others.append({"test": f"{suite}.{method}", "result": TEST_RESULTS[status], "reason": (detail or "")[:200]})
    if summary is None or {k: v for k, v in summary.items() if k not in OTHER_LINES} != counts:
        return None
    return {"passed": dict(sorted(suites.items())), "others": sorted(others, key=lambda item: item["test"])}


def collect(fetch=github) -> dict:
    runs = json.loads(fetch(f"actions/workflows/{Path(WORKFLOW).name}/runs?branch=main&event=push&status=completed&per_page=20"))
    # only builds of the main branch of the project itself. A cancelled run was replaced by a newer one
    run = next((run for run in runs["workflow_runs"] if run["conclusion"] in ("success", "failure")
                and run["event"] == "push" and run["head_branch"] == "main" and run["path"] == WORKFLOW
                and run["head_repository"]["full_name"] == REPOSITORY), None)
    if run is None:
        raise EvidenceError("no completed CI run of main found")
    sha = run["head_sha"]
    jobs = json.loads(fetch(f"actions/runs/{int(run['id'])}/jobs?per_page=100"))["jobs"]
    pom = fetch(f"contents/pom.xml?ref={sha}", True).decode()
    cli = re.search(r"<artifactId>keycloak-config-cli</artifactId>.*?<version>([\w.-]+)</version>", pom, flags=re.S)

    rows = []
    for row in matrix(fetch(f"contents/{WORKFLOW}?ref={sha}", True).decode()):
        job = next((job for job in jobs if re.match(rf"build \({re.escape(row['keycloak'])}[,)]", job["name"])), None)
        checked = row.pop("checked")
        row["build"] = BUILD_RESULTS.get(job["conclusion"], "unknown") if job else "missing"
        row["checks"] = None
        if job and checked and row["build"] in ("passed", "failed"):
            row["checks"] = parse_checks(fetch(f"actions/jobs/{int(job['id'])}/logs").decode(errors="replace"), row["keycloak"])
        rows.append(row)
    return {"run": int(run["id"]), "finished": run["updated_at"], "revision": sha,
            "cli": cli[1] if cli else None, "versions": rows}


def refresh(path: Path = EVIDENCE, fetch=github) -> dict:
    """Replaces the file, but only after everything was read and can be shown."""
    evidence = collect(fetch)
    render(evidence, datetime.now(timezone.utc))
    temporary = path.with_suffix(".tmp")
    temporary.write_text(json.dumps(evidence, indent=2) + "\n", encoding="utf-8")
    temporary.replace(path)
    return evidence


# --- show ------------------------------------------------------------------------------------------------------------

def text(value) -> str:
    """Plain text in a Markdown table, whatever is in the value."""
    if value in (None, ""):
        return "unknown"
    escaped = html.escape(" ".join(str(value).split()))
    return re.sub(r"[\\`*_{}\[\]()#+!|~:@]", lambda match: f"&#{ord(match[0])};", escaped)


def test_name(value: str) -> str:
    """A name that can wrap between its words, so that the table fits on the page."""
    return "<wbr>".join(text(word) for word in re.split(r"(?<=[a-z0-9.])(?=[A-Z])|(?<=\.)", value) if word)


def checks_summary(row: dict) -> str:
    checks = row.get("checks")
    if not checks:
        return "not recorded"
    counts = Counter({"passed": sum(checks["passed"].values())})
    counts.update(item["result"] for item in checks["others"])
    return ", ".join(f"{count} {text(result)}" for result, count in counts.items())


def render(evidence: dict, now: datetime) -> str:
    finished = datetime.fromisoformat(evidence["finished"].replace("Z", "+00:00"))
    revision, run = evidence["revision"], int(evidence["run"])
    if not re.fullmatch(r"[0-9a-f]{40}", revision):
        raise EvidenceError("invalid revision")
    versions = sorted(evidence["versions"], key=lambda row: [int(part) for part in row["keycloak"].split(".")], reverse=True)
    lines = []
    if now - finished > STALE_AFTER:
        lines += ['!!! warning "These results are old"', "",
                  f"    The last results are from {finished:%d %B %Y}. Newer builds are not included.", ""]
    lines += [
        "| CI run | |", "| --- | --- |",
        f"| Finished | {finished:%d %B %Y, %H:%M} UTC |",
        f"| Run | [{run}](https://github.com/{REPOSITORY}/actions/runs/{run}) |",
        f"| CLI revision | [`{revision[:8]}`](https://github.com/{REPOSITORY}/commit/{revision}) |",
        f"| CLI version | {text(evidence.get('cli'))} |", "",
        "| Keycloak | Admin client | Build | Integration tests |", "| --- | --- | --- | --- |",
        *(f"| {text(row['keycloak'])} | {text(row.get('admin_client'))} | {text(row.get('build'))} | {checks_summary(row)} |"
          for row in versions), "",
    ]
    for row in versions:
        if not row.get("checks"):
            continue
        groups = defaultdict(list)
        for item in row["checks"]["others"]:
            groups[item["result"], item["reason"]].append(item["test"])
        lines += [f"## Keycloak {text(row['keycloak'])}", ""]
        if groups:
            lines += ["| Result | Reason | Tests |", "| --- | --- | --- |"]
            lines += [f"| {text(result)} | {text(reason)} | {'<br>'.join(test_name(test) for test in tests)} |"
                      for (result, reason), tests in sorted(groups.items())]
            lines.append("")
        lines += ['??? note "Passed tests per class"', "", "    | Test class | Passed |", "    | --- | --- |"]
        lines += [f"    | {text(suite)} | {int(count)} |" for suite, count in row["checks"]["passed"].items()]
        lines.append("")
    return "\n".join(lines)


def on_page_markdown(markdown, page, config, files):
    """MkDocs hook: fills in the results on their page."""
    if page.file.src_uri != PAGE:
        return markdown
    if MARKER not in markdown:
        raise EvidenceError(f"{PAGE} does not contain {MARKER}")
    return markdown.replace(MARKER, render(json.loads(EVIDENCE.read_text(encoding="utf-8")), datetime.now(timezone.utc)))


def main() -> int:
    try:
        evidence = refresh()
    except (EvidenceError, OSError, KeyError, TypeError, ValueError) as error:
        print(f"::warning::CI results are not refreshed, the page keeps the previous ones: {type(error).__name__}", file=sys.stderr)
        return 1
    print(f"CI results of run {evidence['run']} ({evidence['finished']}), {len(evidence['versions'])} Keycloak versions")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
