#!/usr/bin/env python3
"""Release the approved iOS version, or let the one in review go live once it is approved.

usage: release_ios_version.py [--dry-run]

Uses the same ASC_KEY_ID / ASC_ISSUER_ID / ASC_KEY_PATH credentials as creative
asset uploads. A version in Pending Developer Release is released right away.
Apple can't cancel that, so this only acts when exactly one version is waiting,
and then checks that the version really moved on. If the version is still waiting
for review or in review, it is switched from manual to automatic release instead.
"""

import argparse
import os
import sys
import time

from ensure_ios_version import all_versions, version_state
from upload_creative_assets import ASC, BUNDLE_ID, errors_text, q


PENDING = "PENDING_DEVELOPER_RELEASE"
UNDER_REVIEW = {"WAITING_FOR_REVIEW", "IN_REVIEW"}
AUTOMATIC = "AFTER_APPROVAL"
CHECKS = 20
CHECK_INTERVAL = 15  # seconds


def describe(version):
    return f"iOS {version['attributes']['versionString']} ({version_state(version)})"


def version_to_release(versions):
    """The approved version if there is one, otherwise the version under review."""
    for states in ({PENDING}, UNDER_REVIEW):
        found = [v for v in versions if version_state(v) in states]
        if len(found) == 1:
            return found[0]
        if found:
            raise ValueError("More than one iOS version could be released: " + ", ".join(map(describe, found)))
    recent = ", ".join(map(describe, versions[:3])) or "none"
    raise ValueError(f"No iOS version is approved or under review. Versions found: {recent}")


def release_after_approval(api, app_id, version):
    """Switch a version under review to automatic release and return its latest copy.

    The caller still has to release it if the approval came in before the switch.
    """
    status, payload = api.call("PATCH", f"/v1/appStoreVersions/{version['id']}", {"data": {
        "type": "appStoreVersions", "id": version["id"], "attributes": {"releaseType": AUTOMATIC},
    }})
    current = next((v for v in all_versions(api, app_id) if v["id"] == version["id"]), version)
    if version_state(current) == PENDING:
        return current
    if status != 200:
        raise ValueError(f"Cannot switch {describe(current)} to automatic release ({status}): {errors_text(payload)}")
    if current["attributes"].get("releaseType") != AUTOMATIC:
        raise ValueError(f"Apple accepted the change, but {describe(current)} still isn't set to automatic release; "
                         "check it in App Store Connect")
    return current


def release(api, app_id, version, sleep=time.sleep):
    """Request the release and return the state the version moved to."""
    status, payload = api.call("POST", "/v1/appStoreVersionReleaseRequests", {"data": {
        "type": "appStoreVersionReleaseRequests",
        "relationships": {"appStoreVersion": {"data": {"type": "appStoreVersions", "id": version["id"]}}},
    }})
    if status != 201:
        raise ValueError(f"Cannot release {describe(version)} ({status}): {errors_text(payload)}")
    # Developers have reported accepted requests that released nothing, so don't trust the 201 alone.
    for _ in range(CHECKS):
        current = next((v for v in all_versions(api, app_id) if v["id"] == version["id"]), None)
        if current is not None and version_state(current) != PENDING:
            return version_state(current)
        sleep(CHECK_INTERVAL)
    raise ValueError(f"Apple accepted the request, but {describe(version)} hasn't changed after "
                     f"{CHECKS * CHECK_INTERVAL // 60} minutes; check it in App Store Connect")


def main(argv=None):
    parser = argparse.ArgumentParser(description="Release the approved iOS version, or the one under review once approved")
    parser.add_argument("--dry-run", action="store_true", help="show what would happen without changing anything")
    args = parser.parse_args(argv)

    api = ASC(os.environ["ASC_KEY_ID"], os.environ["ASC_ISSUER_ID"], os.environ["ASC_KEY_PATH"])
    apps = api.must("GET", "/v1/apps" + q({"filter[bundleId]": BUNDLE_ID}))["data"]
    if len(apps) != 1:
        sys.exit(f"Expected one app with bundle id {BUNDLE_ID}, found {len(apps)}")
    app_id = apps[0]["id"]
    try:
        version = version_to_release(all_versions(api, app_id))
        if version_state(version) != PENDING:
            if version["attributes"].get("releaseType") == AUTOMATIC:
                print(f"{describe(version)} is already set to release automatically after approval")
                return
            if args.dry_run:
                print(f"Dry run: would set {describe(version)} to release automatically after approval")
                return
            version = release_after_approval(api, app_id, version)
            if version_state(version) != PENDING:
                print(f"{describe(version)} will now release automatically after approval")
                return
        if args.dry_run:
            print(f"Dry run: would release {describe(version)}")
            return
        print(f"Releasing {describe(version)}")
        state = release(api, app_id, version)
    except ValueError as error:
        sys.exit(str(error))
    print(f"Released iOS {version['attributes']['versionString']}, now {state}")


if __name__ == "__main__":
    main()
