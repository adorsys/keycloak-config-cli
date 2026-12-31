"""Check named integration scenarios in Maven Failsafe reports. No third-party dependencies."""

import argparse
from collections import Counter
from pathlib import Path
import xml.etree.ElementTree as ET


SERVICE = "de.adorsys.keycloak.config.service."
FIXTURES = Path(__file__).resolve().parents[2] / "src/test/java/de/adorsys/keycloak/config/service"
CHECKSUM_GUARD = "requires cross-realm permissions"
CURRENT = "26.8.3"
LEGACY = "25.0.1"


def scenarios(suite, methods):
    return {f"{SERVICE}{suite}#{method}" for method in methods.split()}


def policy(version):
    required = scenarios("ImportDryRunIT", "shouldPlanChangesWithoutApplyingThem")
    skips = {}
    excluded = {}

    def expect_skip(reason, cases):
        skips.update(dict.fromkeys(cases, reason))

    expect_skip("Legacy profile switch removed in Keycloak 23", scenarios("ImportUserProfileIT", """
        shouldCreateRealmButNoUserProfileEnabled
        shouldUpdateRealmByRemoveProfileWhenSwitchedOff
    """))

    passkeys = scenarios("ImportRealmWithPasskeyPropertiesIT", """
        shouldImportRealmWithPasskeysEnabled
        shouldImportRealmWithPasskeysDisabled
        shouldPreservePasskeySettingsWhenUpdatingRealm
    """)
    organizations = scenarios("ImportOrganizationsIT", """
        shouldImportOrganizations
        shouldImportManyOrganizationsWithPagination
        shouldImportAndKeepOrganizationDomainRouting
        shouldImportIndependentLinkSettingsForSharedIdentityProviderIdempotently
        shouldManageOrganizationMembersBeyondFirstPage
        shouldFailImportWhenKeycloakRefusesAnOrganizationChange
        shouldImportOrganizationGroups
    """)
    organizations |= scenarios("ImportOrganizationsBeyondFirstPageIT", """
        shouldNotDeleteOrganizationsWhenTheImportFails
        shouldUpdateTheLastAndDeleteOnlyOmittedOrganizations
    """)
    organizations |= scenarios("ImportOrganizationsBeyondFirstPageNoDeleteIT", "shouldKeepOmittedOrganizations")

    for suite in ("DefaultChecksumKeyIT", "PerResourceChecksumKeyIT", "FailWhenChecksumChangedIT"):
        methods = ("hasToBeUpdated_with_multiple_files_fails" if suite == "FailWhenChecksumChangedIT"
                   else "hasToBeUpdated_with_single_file hasToBeUpdated_with_multiple_files")
        cases = scenarios(suite, methods)
        required.update(cases)
        # Retire this exception as soon as #1909 removes the fixture guard, in either merge order.
        if version == CURRENT and CHECKSUM_GUARD in (FIXTURES / f"{suite}.java").read_text():
            expect_skip("#1909 cross-realm fixture, review when the guard is removed or 26.8.3 changes", cases)

    if version == CURRENT:
        required.update(passkeys, organizations)
        old_authz = scenarios("ImportClientsIT", """
            shouldAddAuthzPoliciesForRealmManagement
            shouldUpdateAuthzPoliciesForRealmManagement
            shouldRemoveClientAndAuthzPoliciesForRealmManagement
            shouldRemoveAuthzPoliciesForRealmManagement
            shouldUpdateAuthzPoliciesPerIdentityProvidersForRealmManagement
            shouldUpdateAuthzPoliciesPerIdentityProvidersWithPlaceholdersForRealmManagement
            shouldUpdateAuthzPoliciesPerRolesWithPlaceholdersForRealmManagement
            shouldUpdateAuthzPoliciesPerGroupsWithPlaceholdersForRealmManagement
            shouldNotTriggerErrorWhenReferencingInvalidUuidInFineGrainedAuthz
            updateRealmWithClientWithMoreThan100RolesInRealmManagementAuthorization
        """)
        expect_skip("FGAP v2 replaces legacy realm-management authorization from 26.2",
                    old_authz | scenarios("ImportExportedRealmIT", "shouldImportExportedRealm"))
    elif version == LEGACY:
        excluded.update(dict.fromkeys(passkeys, "Pre-26 profile excludes passkey settings introduced in 26.7"))
        excluded.update(dict.fromkeys(organizations, "pre-keycloak26 excludes the organization tests at compile time"))
        expect_skip("keycloak/keycloak#40689, review when moving off 25.0.1",
                    scenarios("ImportParallelImportIT", "shouldUpdateRealm"))
        expect_skip("Profile default values require 26.4", scenarios("ImportUserProfileIT", "shouldCreateRealmWithDefaultValue"))
        expect_skip("Identity provider types require 26.5", scenarios("ImportIdentityProviderTypesIT", """
            shouldCreateIdentityProviderWithTypes shouldUpdateIdentityProviderWithTypes
        """))
        expect_skip("Persistent invitations require 26.5", scenarios("OrganizationInvitationLifecycleIT",
                    "shouldSendOnceAndPreserveInvitationDuringFullImport"))
        expect_skip("Workflow API unavailable on 25.0.1", scenarios("ImportWorkflowsIT", """
            shouldCreateRealmWithWorkflow shouldNotUpdateUnchangedWorkflow shouldUpdateWorkflow
            shouldDeleteRemovedWorkflow shouldCreateWorkflowFromYamlWithUnquotedOnKey
        """))
        expect_skip("Workflow concurrency requires 26.6", scenarios("ImportWorkflowConcurrencyIT",
                    "shouldRestartAndCancelImportedWorkflowsOnLogin"))
        fgap = scenarios("ImportAuthorizationFgapV2CompatibilityIT", """
            shouldCreateRealmWithAuthorizationSettingsWhenFgapV2IsActive
            shouldUpdateAuthorizationSettingsWhenFgapV2Returns501
            shouldHandleRealmManagementPermissionsWhenFgapV2Active
            shouldGracefullyHandleFgapV2Http501Errors
            shouldHandleAuthorizationResourceCreationWithFgapV2
            shouldHandleAdminPermissionsClientGracefully
            shouldImportV2AuthorizationSchemaSuccessfully
            shouldImportAdminPermissionsPoliciesAndScopePermissions
            shouldSkipAdminPermissionsClientWhenIncludedInImport
            shouldTransformResourcePlaceholdersCorrectlyForFgapV2
        """)
        fgap.update(scenarios("ImportFgapV2SkipIT", "shouldSkipAdminPermissionsClientOnUpdate shouldHandleAdminPermissionsWithPolicies"))
        fgap.update(scenarios("ImportFgapV2SkipServerInfoIT", "shouldImportAdminPermissionsClientWithFlowOverride"))
        expect_skip("FGAP v2 requires 26.2", fgap)
    else:
        raise ValueError(f"No reviewed Failsafe policy for {version}")
    return required, skips, excluded


def read_report(path):
    suite = ET.parse(path).getroot()
    cases = suite.findall("testcase")
    if suite.tag != "testsuite" or int(suite.get("tests", "-1")) != len(cases):
        raise ValueError("invalid suite or test count")
    for tag, attr in (("skipped", "skipped"), ("failure", "failures"), ("error", "errors")):
        if attr in suite.attrib and int(suite.get(attr)) != len(suite.findall(f"testcase/{tag}")):
            raise ValueError(f"inconsistent {attr} count")
    results = []
    for case in cases:
        if not case.get("classname", "").strip() or not case.get("name", "").strip():
            raise ValueError("unnamed testcase")
        name = f"{case.get('classname')}#{case.get('name')}"
        outcomes = [node.tag for node in case if node.tag in ("skipped", "error", "failure")]
        if len(outcomes) > 1:
            raise ValueError("conflicting outcomes")
        retries = sum(node.tag in ("flakyFailure", "flakyError", "rerunFailure", "rerunError") for node in case)
        if not outcomes and (case.find("rerunError") is not None or case.find("rerunFailure") is not None):
            raise ValueError("failed retry without an initial failure")
        results.append((name, outcomes[0] if outcomes else "pass", retries))
    return suite.get("name"), results


def check(directory, version, required, skips, excluded):
    seen = set()
    empty_suites = {}
    counts = Counter()

    def report(status, name, detail=""):
        counts[status] += int(detail) if status == "retries" else 1
        print(" ".join(f"{version} {status} {name} {detail}".split()))

    for path in sorted(directory.glob("TEST-*.xml")):
        try:
            suite, results = read_report(path)
            if not results:
                empty_suites[path.name] = suite
            for name, outcome, retries in results:
                seen.add(name)
                if retries:
                    report("retries", name, str(retries))
                if outcome == "skipped":
                    report("expected-skip" if name in skips else "unexpected-skip", name, skips.get(name, ""))
                else:
                    report(outcome, name)
                    if name in skips:
                        report("stale-exception", name, skips[name])
        except (ET.ParseError, OSError, ValueError) as exc:
            report("invalid-report", path.name, str(exc))

    # Failsafe can write an empty parent report when JUnit runs tests in Outer$Nested.
    for filename, suite in empty_suites.items():
        if not suite or not any(name.startswith(f"{suite}$") for name in seen):
            report("invalid-report", filename, "empty test suite")
    if not seen and not counts["invalid-report"]:
        report("invalid-report", "No Failsafe test cases found")
    for name in sorted(required - seen):
        report("missing", name)
    for name in sorted(skips.keys() - seen - required):
        report("stale-exception", name, skips[name])
    for name, reason in sorted(excluded.items()):
        report("stale-exception" if name in seen else "not-applicable", name, reason)
    print(version, " ".join(f"{status}={count}" for status, count in sorted(counts.items())))
    return bool(counts.keys() - {"pass", "expected-skip", "not-applicable", "retries"})


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("version", choices=(CURRENT, LEGACY))
    parser.add_argument("reports", nargs="?", type=Path, default=Path("target/failsafe-reports"))
    args = parser.parse_args()
    raise SystemExit(check(args.reports, args.version, *policy(args.version)))
