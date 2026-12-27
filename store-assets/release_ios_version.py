#!/usr/bin/env python3
"""Release the approved iOS version that is waiting in Pending Developer Release.

usage: release_ios_version.py [--dry-run]

Uses the same ASC_KEY_ID / ASC_ISSUER_ID / ASC_KEY_PATH credentials as creative
asset uploads. Apple can't cancel a release request, so this only acts when
exactly one version is waiting, and then checks that the version really moved on.
"""

import argparse
import os
import sys
import time

from ensure_ios_version import all_versions, version_state
from upload_creative_assets import ASC, BUNDLE_ID, errors_text, q


PENDING = "PENDING_DEVELOPER_RELEASE"
CHECKS = 20
CHECK_INTERVAL = 15  # seconds


def describe(version):
    return f"iOS {version['attributes']['versionString']} ({version_state(version)})"


def pending_version(versions):
    pending = [v for v in versions if version_state(v) == PENDING]
    if len(pending) == 1:
        return pending[0]
    if pending:
        raise ValueError("More than one iOS version is waiting for release: " + ", ".join(map(describe, pending)))
    recent = ", ".join(map(describe, versions[:3])) or "none"
    raise ValueError(f"No approved iOS version is waiting for release. Versions found: {recent}")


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
    parser = argparse.ArgumentParser(description="Release the approved iOS version")
    parser.add_argument("--dry-run", action="store_true", help="show the version without releasing it")
    args = parser.parse_args(argv)

    api = ASC(os.environ["ASC_KEY_ID"], os.environ["ASC_ISSUER_ID"], os.environ["ASC_KEY_PATH"])
    apps = api.must("GET", "/v1/apps" + q({"filter[bundleId]": BUNDLE_ID}))["data"]
    if len(apps) != 1:
        sys.exit(f"Expected one app with bundle id {BUNDLE_ID}, found {len(apps)}")
    app_id = apps[0]["id"]
    try:
        version = pending_version(all_versions(api, app_id))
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
