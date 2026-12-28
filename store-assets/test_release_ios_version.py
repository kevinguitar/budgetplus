"""Test the iOS production release with a fake API; never sign in or release."""

from contextlib import redirect_stdout
import io
import os
import unittest
from unittest.mock import patch

from release_ios_version import CHECKS, main, release, version_to_release


def version(number, state, release_type="MANUAL"):
    return {"id": "id-" + number, "type": "appStoreVersions",
            "attributes": {"versionString": number, "appVersionState": state, "releaseType": release_type}}


PENDING = version("1.8.0", "PENDING_DEVELOPER_RELEASE")
WAITING = version("1.8.0", "WAITING_FOR_REVIEW")
AUTOMATIC = version("1.8.0", "WAITING_FOR_REVIEW", "AFTER_APPROVAL")
APP = {"id": "app-id"}
LIVE = version("1.7.3", "READY_FOR_DISTRIBUTION")


class FakeASC:
    """Serves each page once, then keeps repeating the last one."""

    def __init__(self, pages, post_status=201, post_payload=None, patch_status=200):
        self.pages = list(pages)
        self.posts = []
        self.post_status = post_status
        self.post_payload = post_payload or {}
        self.patches = []
        self.patch_status = patch_status

    def must(self, method, path):
        assert method == "GET", method
        return {"data": self.pages.pop(0) if len(self.pages) > 1 else self.pages[0]}

    def call(self, method, path, body):
        if method == "PATCH":
            self.patches.append((path, body))
            return self.patch_status, {} if self.patch_status == 200 else {
                "errors": [{"code": "STATE_ERROR", "detail": "Not editable"}]}
        self.posts.append((method, path, body))
        return self.post_status, self.post_payload


class ReleaseIOSVersionTests(unittest.TestCase):
    def run_main(self, api, *args):
        env = {"ASC_KEY_ID": "test", "ASC_ISSUER_ID": "test", "ASC_KEY_PATH": "/unused/key"}
        output = io.StringIO()
        with patch.dict(os.environ, env), patch("release_ios_version.ASC", return_value=api), \
                redirect_stdout(output):
            main(list(args))
        return output.getvalue()

    def test_picks_the_only_approved_version(self):
        self.assertEqual(version_to_release([LIVE, PENDING]), PENDING)

    def test_picks_the_version_under_review_only_when_none_is_approved(self):
        in_review = version("1.8.1", "IN_REVIEW")
        self.assertEqual(version_to_release([in_review, LIVE]), in_review)
        self.assertEqual(version_to_release([in_review, PENDING]), PENDING)

    def test_nothing_or_several_waiting_is_an_error(self):
        with self.assertRaisesRegex(ValueError, r"1\.8\.0 \(REJECTED\)"):
            version_to_release([version("1.8.0", "REJECTED"), LIVE])
        with self.assertRaisesRegex(ValueError, "More than one"):
            version_to_release([PENDING, version("1.8.1", "PENDING_DEVELOPER_RELEASE")])

    def test_release_targets_the_version_and_waits_for_the_state_change(self):
        api = FakeASC([[PENDING, LIVE], [version("1.8.0", "PROCESSING_FOR_DISTRIBUTION"), LIVE]])
        waits = []
        self.assertEqual(release(api, "app-id", PENDING, sleep=waits.append), "PROCESSING_FOR_DISTRIBUTION")
        self.assertEqual(len(waits), 1)
        self.assertEqual(api.posts, [("POST", "/v1/appStoreVersionReleaseRequests", {"data": {
            "type": "appStoreVersionReleaseRequests",
            "relationships": {"appStoreVersion": {"data": {"type": "appStoreVersions", "id": "id-1.8.0"}}},
        }})])

    def test_rejected_request_reports_apples_reason(self):
        api = FakeASC([[PENDING]], post_status=403,
                      post_payload={"errors": [{"code": "FORBIDDEN", "detail": "Missing permission"}]})
        with self.assertRaisesRegex(ValueError, "403.*Missing permission"):
            release(api, "app-id", PENDING, sleep=lambda _: None)

    def test_accepted_request_that_changes_nothing_fails_without_a_second_request(self):
        api = FakeASC([[PENDING]])
        waits = []
        with self.assertRaisesRegex(ValueError, "check it in App Store Connect"):
            release(api, "app-id", PENDING, sleep=waits.append)
        self.assertEqual(len(waits), CHECKS)
        self.assertEqual(len(api.posts), 1)

    def test_dry_run_never_sends_a_release_request(self):
        api = FakeASC([[{"id": "app-id"}], [PENDING, LIVE]])
        self.assertIn("would release iOS 1.8.0", self.run_main(api, "--dry-run"))
        self.assertEqual(api.posts, [])

    def test_main_releases_the_pending_version(self):
        api = FakeASC([[{"id": "app-id"}], [PENDING, LIVE], [version("1.8.0", "READY_FOR_DISTRIBUTION"), LIVE]])
        self.assertIn("Released iOS 1.8.0, now READY_FOR_DISTRIBUTION", self.run_main(api))
        self.assertEqual(len(api.posts), 1)

    def test_main_switches_a_version_under_review_to_automatic_release(self):
        api = FakeASC([[APP], [WAITING, LIVE], [AUTOMATIC, LIVE]])
        self.assertIn("will now release automatically", self.run_main(api))
        self.assertEqual(api.patches, [("/v1/appStoreVersions/id-1.8.0", {"data": {
            "type": "appStoreVersions", "id": "id-1.8.0", "attributes": {"releaseType": "AFTER_APPROVAL"},
        }})])
        self.assertEqual(api.posts, [])

    def test_already_automatic_version_is_left_alone(self):
        api = FakeASC([[APP], [AUTOMATIC, LIVE]])
        self.assertIn("already set", self.run_main(api))
        self.assertEqual((api.patches, api.posts), ([], []))

    def test_dry_run_never_switches_the_release_type(self):
        api = FakeASC([[APP], [WAITING, LIVE]])
        self.assertIn("would set iOS 1.8.0", self.run_main(api, "--dry-run"))
        self.assertEqual((api.patches, api.posts), ([], []))

    def test_version_approved_during_the_switch_is_released(self):
        for status in (200, 409):
            with self.subTest(patch_status=status):
                api = FakeASC([[APP], [WAITING], [PENDING], [version("1.8.0", "READY_FOR_DISTRIBUTION")]],
                              patch_status=status)
                self.assertIn("Released iOS 1.8.0", self.run_main(api))
                self.assertEqual(len(api.posts), 1)

    def test_switch_that_apple_refuses_or_ignores_fails(self):
        with self.assertRaisesRegex(SystemExit, "409.*Not editable"):
            self.run_main(FakeASC([[APP], [WAITING]], patch_status=409))
        with self.assertRaisesRegex(SystemExit, "still isn't set"):
            self.run_main(FakeASC([[APP], [WAITING]]))


if __name__ == "__main__":
    unittest.main()
