"""Select Maven compatibility options for a Keycloak server version."""

import argparse
import re


def select(version):
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        raise ValueError(f"Expected a Keycloak version in major.minor.patch format: {version}")
    parts = tuple(map(int, version.split(".")))

    if parts < (22, 0, 0):
        return "-Ppre-keycloak22", "-Dresteasy.version=4.7.7.Final"
    if parts < (23, 0, 0):
        return "-Ppre-keycloak23", ""
    if parts < (26, 0, 0):
        return "-Ppre-keycloak26", ""
    if parts < (26, 4, 0):
        return "-Ppre-keycloak26-4", ""
    if parts < (26, 7, 0):
        return "-Ppre-keycloak26-7", ""
    # Newer versions must exercise the full feature set.
    return "", ""


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("version")
    args = parser.parse_args()
    profile, resteasy = select(args.version)
    print(f"COMPATIBILITY_PROFILE={profile}")
    print(f"ADJUSTED_RESTEASY_VERSION={resteasy}")
