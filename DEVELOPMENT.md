# Autonomous development strategy

Approved: Product-First, Expectation-Driven, Evidence-Based, Resource-Efficient, Risk-Based Security, Autonomous, Release-Oriented Development.

## Principles

Product-First: deliver usable end-to-end workflows before speculative abstractions. Expectation-Driven: reliability contracts, observed behavior and user needs define implementation priorities. Evidence-Based: every diagnostic capability and claim has bounded, reproducible supporting evidence; unknown is not healthy. Resource-Efficient: event-driven, bounded and measured; optimize only demonstrated problems without sacrificing truth. Risk-Based Security: preserve security, privacy, integrity, repository protections and mandatory acceptance. Focus review and remediation on demonstrated exposure, impact, practical mitigations and uncertainty. Reuse valid unchanged evidence; distinguish unavailable evidence from confirmed defects. Autonomous: once explicitly authorized, independently implement, test, remediate and integrate approved work. Release-Oriented: complete the approved product scope, satisfy release gates and publish only authorized releases, then maintain rather than expand for its own sake.

Product maturity is the execution priority: complete existing product scope and practical UX before additional research or new features. Do not mistake research, documentation, a green build or a development version for product completion.

## Execution loop

1. Recover actual repository state (default branch, head, open PRs, applicable CI/evidence, active milestone and checkpoint) and available execution capabilities. Read AGENTS.md and relevant policies; reuse prior verified findings.
2. Select the next high-value unblocked task from ROADMAP.md, product acceptance, findings and existing issues. Prefer work that closes an actual user workflow or blocker. Group related edits; inspect only relevant unchanged sources except when a full review is required.
3. Implement a focused change using the approved architecture and scope; test the appropriate positive, negative, unknown and recovery cases. Start targeted checks, then expand to necessary integration/release checks. No speculative rewrites, excessive research or repeated unchanged expensive checks.
4. Remediate findings and record actual evidence, limitations and coverage. Full audit/refactoring requests always cover the entire repository unless explicitly narrowed by the owner; do not reduce to a diff or recently changed modules. Reuse valid evidence without shrinking audit coverage.
5. Use protected PR-only squash integration, expected head and relevant required CI; no bypass, weakened policies or invented approval. Classify the change under ADR-0008 and record a proportionate technical/security disposition. Ordinary changes may be reviewed and integrated by the implementation agent. Obtain actual attributable exact-head independent approval for material threat-model changes, critical security mechanisms, production signing boundaries and first stable release acceptance. If a required independent gate is blocked, leave that change unmerged and continue independent work. Enable protected auto-merge only for eligible changes with all applicable reviews and protections enforced. Verify actual main after merge.
6. Maintain persistent CHECKPOINT.md, milestone status, relevant capability evidence and user-facing documentation. Continue with the next useful task without unnecessary confirmation within the approved authorization. Stop at a genuine unavoidable blocker, completed authorized scope, meaningful delivery boundary or necessary context handoff.

## Cross-environment continuity

GitHub is canonical, not the current chat, machine or tool session. Work with available Codex web/desktop (macOS/Windows) capabilities, GitHub connectors and GitHub Actions; do not assume persistent local checkout or credentials. CI uses reproducible hosted Linux where approved. Emulator tests are valuable but do not replace mandatory physical Android acceptance or energy measurements. Record exact commit, artifact, device/OS, command, actual outcome and limitations in docs/evidence. Verify actual availability rather than claiming access. Start valid long-running tests early; no invented or shortened 30-day evidence.

Checkpoint records active milestone, verified main/PR/CI state, completed scope, remaining tasks, evidence paths, blockers and next concrete steps. Keep only current relevant state, refer to ADRs and repository history instead of duplicating old logs. Before essential chat context risks being lost, produce a compact handoff with these details and the full-audit coverage if relevant; no routine handoff when sufficient context remains. End each handoff with: NEXT CHAT: continue from this handoff; do not restart completed work unless verification requires it.

## Authority and blockers

Planning approval is not implementation or publication authorization. Until owner explicitly authorizes implementation, remain in M0 documentation and decision closure. Once authorized, proceed across approved milestones without asking for routine implementation confirmation. Do not invent permission to publish, enable real payments, modify a locked brand mark, change approved tier boundaries, spend money, change scope or relax security. Preserve the approved application ID and namespace com.sl.uptivue (ADR-0006). Preserve Unified Signing Identity (ADR-0007). Practical signing setup, unresolved prices/limits, legal terms and merchant access require applicable decisions/evidence. Follow release-only delivery and the Password Generator signing-workflow reference in ADR-0007. Ordinary CI has no production signing secrets; use isolated temporary CI signing only for necessary internal release-configuration checks. Owner installs only official permanently signed release APKs. Never expose signing secrets. If a gate needs owner, independent reviewer, device or store access, record the exact blocker and continue independently executable work. Do not silently skip mandatory tests, audits or requirements. Paid-channel blockers do not stop independent Free work; follow RELEASE_CRITERIA.md.

## Stable toolchain modernization

Follow the [toolchain modernization plan](docs/toolchain-modernization.md). Recheck official stable compatibility at execution, prefer the latest mutually supported and actually verified combination, isolate coherent upgrades from feature development, and preserve strict dependency verification, mandatory CI, signing isolation, applicable risk-based/independent review and physical acceptance. Never accept generated dependency checksums or dismiss advisories solely because a component is outside application runtime. Preserve the previous verified baseline and protected rollback path.

## Completion

Maturity requires complete approved functional scope, usable Free and Pro within their agreed boundaries, all applicable release gates, actual authorized publication and post-release verification. Transition to maintenance once achieved. Fix real bugs and security issues, maintain platform compatibility, and use actual feedback for improvements. Do not generate speculative milestones merely to continue activity.

## Versioning

Use only numeric MAJOR.MINOR.PATCH product versions, with three nonnegative integer components and no leading zeros except zero itself (for example 0.1.0 or 1.0.0). No alphabetic prefixes or suffixes, prerelease identifiers, build metadata or other qualifiers in versionName, release versions, Git release tags or artifact version identifiers. Keep readiness, testing stage and release-channel labels separate from the version number. Android versionCode must increase monotonically for published builds. Apply this policy to project versions, not third-party dependency identifiers or internal milestone labels.
