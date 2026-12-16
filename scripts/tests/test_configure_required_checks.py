import copy
from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from configure_required_checks import ACTIONS_APP, CONTEXTS, rule_payload, check_success


class RulesetPlanTest(unittest.TestCase):
    def setUp(self):
        self.rules = {
            "id": 29126977, "source": "StanleyLl0yd/uptivue", "source_type": "Repository",
            "name": "Default branch baseline protection", "target": "branch", "enforcement": "active",
            "bypass_actors": [], "current_user_can_bypass": "never",
            "conditions": {"ref_name": {"exclude": [], "include": ["~DEFAULT_BRANCH"]}},
            "rules": [{"type": "deletion"}, {"type": "non_fast_forward"}, {"type": "required_linear_history"},
                      {"type": "pull_request", "parameters": {
                          "dismiss_stale_reviews_on_push": True, "required_review_thread_resolution": True,
                          "allowed_merge_methods": ["squash"], "required_approving_review_count": 0}}],
        }

    def test_preserves_existing_rules_and_no_bypass(self):
        original = copy.deepcopy(self.rules)
        planned = rule_payload(self.rules)
        self.assertEqual(self.rules, original)
        self.assertEqual(planned["rules"][:-1], original["rules"])
        self.assertEqual(planned["bypass_actors"], [])
        target = planned["rules"][-1]
        self.assertTrue(target["parameters"]["strict_required_status_checks_policy"])
        self.assertEqual(target["parameters"]["required_status_checks"],
                         [{"context": name, "integration_id": ACTIONS_APP} for name in CONTEXTS])
        self.assertEqual(rule_payload(self.rules | {"rules": planned["rules"]}), planned)

    def test_refuses_changed_protection_or_existing_rule(self):
        for modified in (self.rules | {"bypass_actors": [{"actor_id": 1}]},
                         self.rules | {"enforcement": "disabled"},
                         self.rules | {"rules": self.rules["rules"][:-1]},
                         self.rules | {"rules": self.rules["rules"] + [{"type": "required_status_checks", "parameters": {}}]}):
            with self.assertRaises(ValueError):
                rule_payload(modified)

    def test_only_exact_successful_actions_checks(self):
        head = "a" * 40
        runs = [{"name": name, "app": {"id": ACTIONS_APP}, "head_sha": head,
                 "status": "completed", "conclusion": "success"} for name in CONTEXTS]
        report = {"total_count": len(runs), "check_runs": runs}
        check_success(head, report)
        for modification in ({"conclusion": "failure"}, {"conclusion": "skipped"},
                             {"status": "queued"}, {"app": {"id": 1}}, {"head_sha": "b" * 40}):
            broken = [dict(runs[0], **modification), *runs[1:]]
            with self.assertRaises(ValueError):
                check_success(head, report | {"check_runs": broken})
