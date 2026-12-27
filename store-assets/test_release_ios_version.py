"""Test the iOS production release with a fake API; never sign in or release."""

from contextlib import redirect_stdout
import io
import os
import unittest
from unittest.mock import patch

from release_ios_version import CHECKS, main, pending_version, release


def version(number, state):
    return {"id": "id-" + number, "type": "appStoreVersions",
            "attributes": {"versionString": number, "appVersionState": state}}


PENDING = version("1.8.0", "PENDING_DEVELOPER_RELEASE")
LIVE = version("1.7.3", "READY_FOR_DISTRIBUTION")


class FakeASC:
    """Serves each page once, then keeps repeating the last one."""

    def __init__(self, pages, post_status=201, post_payload=None):
        self.pages = list(pages)
        self.posts = []
        self.post_status = post_status
        self.post_payload = post_payload or {}

    def must(self, method, path):
        assert method == "GET", method
        return {"data": self.pages.pop(0) if len(self.pages) > 1 else self.pages[0]}

    def call(self, method, path, body):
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
        self.assertEqual(pending_version([LIVE, PENDING]), PENDING)

    def test_nothing_or_several_waiting_is_an_error(self):
        with self.assertRaisesRegex(ValueError, r"1\.8\.0 \(IN_REVIEW\)"):
            pending_version([version("1.8.0", "IN_REVIEW"), LIVE])
        with self.assertRaisesRegex(ValueError, "More than one"):
            pending_version([PENDING, version("1.8.1", "PENDING_DEVELOPER_RELEASE")])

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


if __name__ == "__main__":
    unittest.main()
