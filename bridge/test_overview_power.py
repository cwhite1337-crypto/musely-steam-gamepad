import sys
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))

import overview  # noqa: E402
import power  # noqa: E402

LOCALCONFIG = '''"UserLocalConfigStore"
{
	"Software"
	{
		"Valve"
		{
			"Steam"
			{
				"apps"
				{
					"42"
					{
						"LastPlayed"		"1700000000"
						"Playtime"		"125"
					}
					"abc"
					{
						"Playtime"		"9"
					}
				}
			}
		}
	}
}
'''


class OverviewTests(unittest.TestCase):
    def test_playtime_parsed_per_app(self):
        apps = overview.parse_apps(LOCALCONFIG)
        self.assertEqual(apps, {"42": {"playtime": 125, "last_played": 1700000000}})

    def test_news_keeps_only_https_links(self):
        payload = {"appnews": {"newsitems": [
            {"title": "Patch", "url": "https://store.steampowered.com/news/1", "date": 5},
            {"title": "Bad", "url": "javascript:alert(1)", "date": 6},
        ]}}
        items = overview.parse_news(payload)
        self.assertEqual([item["title"] for item in items], ["Patch"])

    def test_total_is_never_below_the_live_session(self):
        with mock.patch.object(overview, "_apps", return_value={"7": {"playtime": 60, "last_played": 1}}), \
                mock.patch.object(overview, "session_seconds", return_value=7200), \
                mock.patch.object(overview, "news", return_value=[]):
            self.assertEqual(overview.overview("7")["playtime_minutes"], 120)

    def test_non_numeric_app_id_rejected(self):
        self.assertIsNone(overview.overview("../etc"))


class PowerTests(unittest.TestCase):
    def test_unknown_action_is_refused_without_running_anything(self):
        with mock.patch.object(power.threading, "Timer") as timer:
            self.assertEqual(power.request("shutdown -h now")["error"], "unsupported_action")
            timer.assert_not_called()

    def test_known_action_is_deferred_so_the_reply_can_be_sent(self):
        with mock.patch.object(power.threading, "Timer") as timer:
            self.assertTrue(power.request("sleep")["ok"])
            timer.assert_called_once()
            timer.return_value.start.assert_called_once()

    def test_falls_back_when_the_first_command_is_refused(self):
        refused = mock.Mock(returncode=1, stderr="Access denied")
        accepted = mock.Mock(returncode=0, stderr="")
        with mock.patch.object(power.subprocess, "run", side_effect=[refused, accepted]) as run:
            self.assertTrue(power._run([["first"], ["second"], ["never"]]))
            self.assertEqual(run.call_count, 2)

    def test_reports_failure_when_every_command_fails(self):
        refused = mock.Mock(returncode=1, stderr="no")
        with mock.patch.object(power.subprocess, "run", return_value=refused):
            self.assertFalse(power._run([["a"], ["b"]]))

    def test_network_reports_a_mac(self):
        self.assertRegex(power.network()["mac"], power.MAC_PATTERN.pattern)


if __name__ == "__main__":
    unittest.main()
