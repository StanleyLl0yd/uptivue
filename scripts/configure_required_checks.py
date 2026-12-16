#!/usr/bin/env python3
"""Owner/admin-only plan or apply required CI contexts; never merge or fabricate review."""
import argparse
import json
import re
import subprocess
import sys

REPO = "StanleyLl0yd/uptivue"
REPO_ID = 1490265088
RULESET = 29126977
ACTIONS_APP = 15368
CONTEXTS = ("release-checks", "blackbox", "codeql", "gitleaks", "dependency-review", "detekt", "ktlint", "isolated-signing")
ENDPOINT = f"repos/{REPO}/rulesets/{RULESET}"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def api(path, payload=None):
    command = ["gh", "api", "--hostname", "github.com", "-H", "Accept: application/vnd.github+json",
               "-H", "X-GitHub-Api-Version: 2026-03-10", path]
    if payload is not None:
        command.extend(["--method", "PUT", "--input", "-"])
    result = subprocess.run(command, input=None if payload is None else json.dumps(payload),
                            check=True, stdout=subprocess.PIPE, text=True, timeout=60)
    return json.loads(result.stdout)


def current_pr(number, expected_head):
    pr = api(f"repos/{REPO}/pulls/{number}")
    require(pr["state"] == "open" and not pr["merged"] and pr["base"]["ref"] == "main" and
            pr["head"]["repo"]["full_name"] == REPO and pr["head"]["sha"] == expected_head,
            "Expected open same-repository PR and exact head")
    require(api(f"repos/{REPO}/git/ref/heads/main")["object"]["sha"] == pr["base"]["sha"],
            "PR base must match actual main")
    return pr


def check_success(head, report):
    require(report["total_count"] <= 100 and len(report["check_runs"]) == report["total_count"],
            "Check listing incomplete")
    for context in CONTEXTS:
        matches = [item for item in report["check_runs"] if item["name"] == context and
                   item.get("app", {}).get("id") == ACTIONS_APP]
        require(len(matches) == 1 and matches[0]["head_sha"] == head and
                matches[0]["status"] == "completed" and matches[0]["conclusion"] == "success",
                f"Required exact-head check not successful: {context}")


def rule_payload(existing):
    require(existing["id"] == RULESET and existing["source"] == REPO and existing["source_type"] == "Repository" and
            existing["target"] == "branch" and existing["enforcement"] == "active" and
            existing["bypass_actors"] == [] and existing["current_user_can_bypass"] == "never",
            "Unexpected ruleset or bypass; refuse change")
    require(existing["conditions"] == {"ref_name": {"exclude": [], "include": ["~DEFAULT_BRANCH"]}},
            "Unexpected default branch conditions")
    rules = existing["rules"]
    require({"deletion", "non_fast_forward", "required_linear_history", "pull_request"} <=
            {rule["type"] for rule in rules}, "Baseline protection missing")
    pr_rules = [rule["parameters"] for rule in rules if rule["type"] == "pull_request"]
    require(len(pr_rules) == 1 and pr_rules[0]["dismiss_stale_reviews_on_push"] and
            pr_rules[0]["required_review_thread_resolution"] and
            pr_rules[0]["allowed_merge_methods"] == ["squash"],
            "Unexpected PR protection")
    target = {"type": "required_status_checks",
              "parameters": {"required_status_checks": [
                  {"context": name, "integration_id": ACTIONS_APP} for name in CONTEXTS],
                  "strict_required_status_checks_policy": True, "do_not_enforce_on_create": False}}
    prior = [rule for rule in rules if rule["type"] == target["type"]]
    if prior:
        require(len(prior) == 1 and prior[0] == target,
                "Existing status rule differs; do not overwrite or weaken it")
    payload = {key: existing[key] for key in ("name", "target", "enforcement", "bypass_actors", "conditions", "rules")}
    return payload | {"rules": rules if prior else [*rules, target]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pr", required=True, type=int)
    parser.add_argument("--head", required=True)
    parser.add_argument("--apply", action="store_true", help="Apply after verifying exact-head checks and current protection")
    args = parser.parse_args()
    require(re.fullmatch(r"[a-f0-9]{40}", args.head), "Full exact-head SHA required")
    repo = api(f"repos/{REPO}")
    require(repo["id"] == REPO_ID and repo["default_branch"] == "main" and repo["permissions"]["admin"],
            "Repository administrator required")
    current_pr(args.pr, args.head)
    check_success(args.head, api(f"repos/{REPO}/commits/{args.head}/check-runs?filter=latest&per_page=100"))
    existing = api(ENDPOINT)
    payload = rule_payload(existing)
    print(json.dumps(payload, indent=2))
    if not args.apply:
        print("Read-only plan; no ruleset change or independent review approval.")
        return 0
    current_pr(args.pr, args.head)
    check_success(args.head, api(f"repos/{REPO}/commits/{args.head}/check-runs?filter=latest&per_page=100"))
    require(api(ENDPOINT) == existing, "Ruleset changed while preparing update")
    if payload["rules"] != existing["rules"]:
        api(ENDPOINT, payload)
    actual = api(ENDPOINT)
    require(rule_payload(actual) == payload and actual["rules"] == payload["rules"],
            "Ruleset readback differs")
    effective = api(f"repos/{REPO}/rules/branches/main")
    matches = [rule for rule in effective if rule["type"] == "required_status_checks" and rule.get("ruleset_id") == RULESET]
    require(len(matches) == 1, "Effective status checks not established")
    expected = next(rule["parameters"] for rule in payload["rules"] if rule["type"] == "required_status_checks")
    require(matches[0]["parameters"] == expected, "Effective required checks differ")
    print("Verified required CI checks; independent review remains a separate mandatory gate. No merge performed.")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (ValueError, KeyError, TypeError, OSError, subprocess.SubprocessError) as error:
        print("Refused or failed:", str(error), file=sys.stderr)
        sys.exit(1)
