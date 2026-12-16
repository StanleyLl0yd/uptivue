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

## Current review and auto-merge prerequisites (2026-12-16)

The eight contexts remain active; no ruleset change. The original UV-ISR-001 missing contexts are remediated. Under owner-revised ADR-0008 ordinary integration uses recorded risk-based disposition, while material security changes and first stable acceptance retain actual independent exact-head approval. Zero required GitHub approving reviews is not evidence of independence. Repository allow_auto_merge=false at readback. Enable protected auto-merge for eligible ordinary changes only after applicable review, current base and unchanged reviewed head, and with protections against later unreviewed changes. Material changes require independently enforceable approval or guarded expected-head squash after independent approval. Do not weaken rules, bypass protection or fabricate status. The historical administration script remains additive and need not be run again. See ADR-0008 and RELEASE_CRITERIA.md.
