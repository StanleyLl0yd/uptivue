# Security

Security by design, least privilege and explicit trust boundaries. Treat all input as untrusted, including platform callbacks, notifications, imported diagnostics, network responses and optional adapters. Strict validation, size bounds, minimal exported IPC, safe TLS verification, standard cryptographic APIs and Android Keystore for keys. No secret or sensitive diagnostic content in logs. No root, accessibility monitoring, device administrator/owner requirement, TLS interception, security bypass or automatic modification of security settings. Optional advanced sources must undergo separate threat-model, policy and benefit review.

Threat model must cover hostile inputs/imports, local access, malicious apps, permission revocation, tampered evidence, dependency compromise, CI and release keys, resource exhaustion and data leakage. Document residual limitations; do not promise tamper-proof evidence on a compromised device.

## Supply chain

GitHub Actions on hosted Linux; protected main, PR-only squash integration, no bypass. Read-only default workflow token; per-job least privilege; pin actions to full commit SHA. No secrets in untrusted PRs or fork workflows; avoid pull_request_target unless strictly justified and isolated. Verify dependencies, restrict repositories, avoid unverified external scripts, minimize third-party actions. Dependabot, dependency review, CodeQL Java/Kotlin, secret scanning and mandatory CI gates. The active main ruleset 29126977 requires eight GitHub Actions contexts with strict up-to-date checks and no bypass (see docs/evidence/m1-required-checks-admin.md). Revalidate effective settings before integration; independent review remains a separate mandatory gate. Independent AI Security Review for security-affecting changes, following [ADR-0008](docs/adr/0008-independent-ai-security-review.md). No self-approval substituted for independent review.

Release signing isolated from PR workflows; persistent release key, separate upload key where Play App Signing applies, protected secrets and backups, never commit keystore/passwords. Verify signatures and document certificate fingerprint. Determine cross-channel signing before publication. SBOM, SHA-256, artifact attestations and build provenance required for releases; do not publish secrets or sensitive build evidence.

Full repository-wide security audit before first stable release and significant threat-model changes; privacy/dependency/release audits as defined in RELEASE_CRITERIA.md. No release with unresolved blocking findings.

## Reporting

Use a private vulnerability reporting channel when configured. Until then, do not disclose exploitable details in public issues. Private reporting contact/process still needs owner configuration; no invented address or response SLA.

## Independent AI Security Review

An actual separate review-only AI agent may satisfy the independent review gate; a qualified independent human reviewer is also eligible. The implementation agent must not review or approve its own changes as an independent reviewer. Bind review evidence to the exact PR base/head, record attributable reviewer provenance, scope, findings, actual checks, limitations and decision. Close blocking findings and obtain renewed independent approval of the revised head. If independent execution is unavailable, keep the security-affecting PR unmerged. Automated checks, branch protections and every applicable physical, audit, signing and release requirement remain mandatory. Full audits retain repository-wide scope. See ADR-0008 for the execution protocol and reviewer brief.
