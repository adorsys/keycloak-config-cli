"""Check that the packaged CLI starts, plans and applies an import. Needs Docker or a running Keycloak. No third-party dependencies."""

import argparse
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parents[2]
REALM = "packaged-cli-check"
CLIENT = "checked-client"
CLI_TIMEOUT = 90
START_TIMEOUT = 180


class CheckFailed(Exception):
    pass


def pom_property(name):
    match = re.search(rf"<{re.escape(name)}>([^<]+)</{re.escape(name)}>", (ROOT / "pom.xml").read_text())
    if not match:
        raise CheckFailed(f"{name} not found in pom.xml")
    return match.group(1)


def realm_file(redirect_uri):
    return {
        "enabled": True,
        "realm": REALM,
        "clients": [{"clientId": CLIENT, "publicClient": True, "redirectUris": [redirect_uri]}],
    }


def check_client(clients, redirect_uri):
    """Fail unless the realm has the client once, with exactly this redirect URI."""
    if len(clients) != 1:
        raise CheckFailed(f"expected one client {CLIENT}, found {len(clients)}")
    actual = clients[0].get("redirectUris")
    if actual != [redirect_uri]:
        raise CheckFailed(f"redirectUris of {CLIENT}: expected {[redirect_uri]}, found {actual}")


class Keycloak:
    def __init__(self, url, user, password):
        self.url = url.rstrip("/")
        self.user = user
        self.password = password

    def request(self, method, path, data=None, token=None):
        headers = {"Authorization": f"Bearer {token}"} if token else {}
        body = urllib.parse.urlencode(data).encode() if data else None
        request = urllib.request.Request(self.url + path, data=body, headers=headers, method=method)
        with urllib.request.urlopen(request, timeout=10) as response:
            content = response.read()
        return json.loads(content) if content else None

    def token(self):
        return self.request("POST", "/realms/master/protocol/openid-connect/token", {
            "grant_type": "password", "client_id": "admin-cli", "username": self.user, "password": self.password,
        })["access_token"]

    def wait_until_ready(self):
        deadline = time.monotonic() + START_TIMEOUT
        while True:
            try:
                return self.token()
            except (OSError, urllib.error.URLError, ValueError) as error:
                if time.monotonic() > deadline:
                    raise CheckFailed(f"Keycloak is not ready after {START_TIMEOUT} seconds: {error}") from error
                time.sleep(2)

    def clients(self):
        return self.request("GET", f"/admin/realms/{REALM}/clients?clientId={CLIENT}", token=self.token())

    def remove_realm(self):
        try:
            self.request("DELETE", f"/admin/realms/{REALM}", token=self.token())
        except urllib.error.HTTPError as error:
            if error.code != 404:
                raise


def run_cli(jar, keycloak, file, *options):
    environment = dict(os.environ, KEYCLOAK_URL=keycloak.url, KEYCLOAK_USER=keycloak.user, KEYCLOAK_PASSWORD=keycloak.password)
    try:
        result = subprocess.run(
            ["java", "-jar", str(jar), f"--import.files.locations={file}", *options],
            env=environment, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, timeout=CLI_TIMEOUT, check=False)
    except subprocess.TimeoutExpired as error:
        raise CheckFailed(f"the CLI did not finish in {CLI_TIMEOUT} seconds") from error
    if result.returncode != 0:
        print(result.stdout, file=sys.stderr)
        raise CheckFailed(f"the CLI exited with {result.returncode}")
    return result.stdout


def run_checks(stage, jar, keycloak, expected_uri):
    """Every step raises on failure, so the last stage is only reached when all of them passed."""
    first, second = "https://first.example.com/*", "https://second.example.com/*"
    with tempfile.TemporaryDirectory() as directory:
        file = Path(directory, "realm.json")

        stage("import a new realm")
        file.write_text(json.dumps(realm_file(first)))
        run_cli(jar, keycloak, file)
        check_client(keycloak.clients(), first)

        stage("plan an update with a dry run")
        file.write_text(json.dumps(realm_file(second)))
        if "UPDATE clients/" not in run_cli(jar, keycloak, file, "--dry-run"):
            raise CheckFailed("the dry run does not plan the update of the client")
        check_client(keycloak.clients(), first)

        stage("apply the update")
        run_cli(jar, keycloak, file)
        check_client(keycloak.clients(), expected_uri or second)


def start_container(version, password):
    name = f"{REALM}-{secrets.token_hex(4)}"
    subprocess.run(
        ["docker", "run", "--detach", "--name", name, "--publish", "127.0.0.1::8080",
         "--env", "KC_BOOTSTRAP_ADMIN_USERNAME=admin", "--env", "KC_BOOTSTRAP_ADMIN_PASSWORD",
         f"quay.io/keycloak/keycloak:{version}", "start-dev"],
        env=dict(os.environ, KC_BOOTSTRAP_ADMIN_PASSWORD=password), stdout=subprocess.DEVNULL, check=True, timeout=START_TIMEOUT)
    return name


def container_url(name):
    port = subprocess.run(["docker", "port", name, "8080/tcp"], stdout=subprocess.PIPE, text=True, check=True, timeout=30).stdout
    return "http://" + port.split()[0]


def write_summary(lines):
    text = "\n".join(lines) + "\n"
    print(text)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as summary:
            summary.write(text)


def main(arguments=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, default=ROOT / "target/keycloak-config-cli.jar")
    parser.add_argument("--keycloak-url", help="use this Keycloak with KEYCLOAK_USER and KEYCLOAK_PASSWORD instead of a container")
    parser.add_argument("--expected-uri", help="expect another redirect URI at the end, to see how a failure looks")
    options = parser.parse_args(arguments)

    started = time.monotonic()
    current = ["read the versions"]
    versions = {}
    container = None
    keycloak = None
    failure = None

    def stage(name):
        current[0] = name
        print(f"{time.monotonic() - started:6.1f}s {name}", flush=True)

    try:
        versions = {"Keycloak": pom_property("keycloak.version"), "Admin client": pom_property("keycloak.client.version")}
        stage("find the JAR")
        if not options.jar.is_file():
            raise CheckFailed(f"{options.jar} does not exist")

        stage("start Keycloak")
        if options.keycloak_url:
            keycloak = Keycloak(options.keycloak_url, os.environ["KEYCLOAK_USER"], os.environ["KEYCLOAK_PASSWORD"])
        else:
            password = secrets.token_urlsafe(16)
            container = start_container(versions["Keycloak"], password)
            keycloak = Keycloak(container_url(container), "admin", password)
        keycloak.wait_until_ready()
        keycloak.remove_realm()

        run_checks(stage, options.jar, keycloak, options.expected_uri)
    except (CheckFailed, KeyError, OSError, ValueError, subprocess.SubprocessError) as error:
        failure = f"{type(error).__name__}: {error}"
    finally:
        if container:
            subprocess.run(["docker", "rm", "--force", "--volumes", container], stdout=subprocess.DEVNULL, check=False, timeout=60)
        elif keycloak:
            try:
                keycloak.remove_realm()
            except OSError as error:
                print(f"Cannot remove the realm: {error}", file=sys.stderr)

    revision = subprocess.run(["git", "rev-parse", "HEAD"], cwd=ROOT, stdout=subprocess.PIPE, text=True, check=False).stdout.strip()
    write_summary([
        "### Packaged CLI check", "",
        "| | |", "| --- | --- |",
        f"| Result | {'failed' if failure else 'passed'} |",
        *([f"| Failed stage | {current[0]} |", f"| Reason | {failure} |"] if failure else []),
        f"| Source | {revision or 'unknown'} |",
        *(f"| {name} | {version} |" for name, version in versions.items()),
        f"| Time | {time.monotonic() - started:.0f} s |",
    ])
    return 1 if failure else 0


if __name__ == "__main__":
    raise SystemExit(main())
