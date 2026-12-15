# Required CI contexts — verified governance state

Verified 2026-12-15 from the active GitHub [ruleset 29126977](https://github.com/StanleyLl0yd/uptivue/rules/29126977) and [coordination evidence](https://github.com/StanleyLl0yd/uptivue/pull/13#issuecomment-7746809144). The administrative rollout is complete for the eight required CI contexts. The ruleset targets the default branch, is active, forbids bypass, deletion and non-fast-forward updates, requires linear history, resolved review threads, stale-review dismissal and PR-only squash. Required checks are strict/up to date, bound to GitHub Actions app 15368:

- release-checks
- blackbox
- codeql
- gitleaks
- dependency-review
- detekt
- ktlint
- isolated-signing

Exact previous PR #13 head 8ef4e94f749395198837dd0de689be2e35975775 had all eight successful, completed app-15368 check runs. Main 879e75c69ef0c9713b5e98210cd648fd51ae5a96 is documentation-only; lack of historical main checks is the bootstrap condition, not a reason to waive the gates. Revalidate current rules, effective enforcement, PR base/head and required checks before protected integration. Direct effective-rule endpoint was not available via the current connector; prior coordination verified effective enforcement, and current ruleset readback independently confirms stored configuration.

## Remaining independent review and auto-merge prerequisite

UV-ISR-001 administrative context configuration is remediated, but technical independent approval enforcement remains open. Required approving review count is zero; an owner-account comment does not automatically enforce independent ADR-0008 approval. Repository allow_auto_merge was false at readback. Do not enable per-PR auto-merge or mark ready merely because the eight checks pass. Require an actual separate review with attributable APPROVED for the current head, explicit closure of applicable blockers, all required CI, current base, and any separate required approval. Never fabricate a review/check or weaken the rules. A protected auto-merge mechanism must continue to enforce independent exact-head approval if the head changes; a stale report or same-identity approval is insufficient. Until that is available, retain the guarded expected-head squash path after all applicable gates, not an unattended merge. No ruleset or repository-setting write is exposed by the current GitHub connector. Do not run the old required-context setup again for this already configured ruleset.

The existing scripts/configure_required_checks.py remains a historical additive administration aid; it requires actual successful contexts and refuses incompatible existing rules. It is not an approval or a prerequisite to repeat the completed setup. See ADR-0008 and RELEASE_CRITERIA.md. No merge, key access or publication follows solely from this evidence.
