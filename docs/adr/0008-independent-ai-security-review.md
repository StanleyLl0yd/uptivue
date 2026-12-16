# ADR-0008: Risk-Based Security Review and Independent Assurance

Status: accepted and revised by owner, 2026-12-16. Supersedes the routine independent-review requirement accepted 2026-12-10; preserves its independence safeguards where applicable.

## Decision

Adopt proportionate Risk-Based Security within the approved development strategy. The implementation agent may autonomously review, test, remediate, integrate and deliver authorized releases. Ordinary development, dependency maintenance and milestone integration do not routinely require separate independent approval. Technical/security review, evidence, substantive security invariants, strict CI, repository protection and applicable acceptance remain mandatory. No change to product scope, architecture, approved threat model or signing identity.

## Classification before integration

- Ordinary: changes within approved threat model and established security mechanisms; use implementation-agent review of actual changes, relevant tests and required CI.
- Material: changes to the threat model, critical security mechanisms (including trust/authorization boundaries, security-critical evidence integrity or cryptography), production signing boundaries, or first stable release acceptance. Require an actual separate independent security review and attributable exact-head approval before the applicable integration or acceptance. Initial activation or material modification of a critical boundary is not ordinary merely because it is a milestone. Assess the actual scope, not the label; if uncertain about a material exposure, resolve classification conservatively.
- Mandatory full repository-wide and full security audits retain their entire scope and existing triggers (including explicit owner requests, first stable and material threat-model changes). Independent approval is additionally required when the material triggers above apply. Do not replace a full audit with diff review or automated checks.

For ordinary changes, record material findings, actual checks, scope, limitations, and a reasoned integration disposition tied to the exact head. Evaluate residual risk by demonstrated exposure, plausible reachable inputs, impact, mitigations and uncertainty. Distinguish confirmed defects from version matches, theoretical pathways, unavailable duplicate evidence and tool limitations. Fix concrete blockers and material unresolved risks; a missing duplicate artifact or inability to prove absolute nonreachability is not automatically a blocker. If uncertainty prevents a defensible decision on a material risk, keep the gate blocked. Reuse unchanged independently validated evidence; never misstate incomplete evidence as a pass, conceal a defect or accept a blanket exception. Record owner/agent authority, scope, mitigations, re-evaluation triggers and separate distribution gates for any residual disposition.

## Independent review when required

A separate review-only AI execution or independent human reviewer is eligible. No self-review, role change, fabricated check or owner-account approval can substitute for actual independence. Reviewer independently obtains actual repository state and examines the complete proposed scope and relevant trust boundaries, dependencies, data flows, tests and build/release configuration; uses but validates material existing evidence. Report exact base/head, attributable provenance, severity, evidence, impact, remediation, verification, limitations and APPROVED / CHANGES_REQUIRED / BLOCKED. Link to PR and checkpoint. Revalidate changed head; explicitly revalidate unchanged reviewed evidence rather than repeating unnecessary work. If required independent approval or material evidence is unavailable, do not integrate the affected change. Continue unblocked work. No new paid service, external disclosure of secrets or production credential access authorized.

## Integration and auto-merge

Require actual applicable review disposition, resolved blocking findings, exact-head required CI, current base, repository protections and separate authorization where applicable. Active ruleset29126977 enforces eight required Actions contexts with strict up-to-date checks and no bypass, PR-only squash. Verify effective protections before integration and verify main afterwards. Ordinary protected integration may use the implementation agent's documented disposition; it is not an independent approval. Enable protected auto-merge only for eligible authorized PRs after classification and required review; ensure later head changes cannot bypass applicable review (freeze eligible head, cancel/reassess on changes, or enforce trusted check). Material PRs need enforceable independent approval or guarded expected-head squash after actual approval, not unattended merge based on green CI. No bypass or weakening rules.

## Transition of existing findings

Preserve prior independent reports and their original decisions. Reassess open findings under this revised policy, using existing evidence and distinguishing integration readiness from release/production activation. Never relabel BLOCKED or CHANGES_REQUIRED as APPROVED. Record a separate implementation-agent disposition citing the owner's revised authorization. M1 disposition is in docs/evidence/m1-risk-based-integration.md. No publication or permanent-key activation follows from this ADR.

## Consequences

Preserve all substantive security, privacy, dependency integrity, signing, product acceptance, physical-device, performance, 30-day soak, full audit, distribution and release authorization requirements. Review effort is proportional to actual risk and product maturity; no exhaustive absolute-safety proof or routine repeated independent review for ordinary changes.
