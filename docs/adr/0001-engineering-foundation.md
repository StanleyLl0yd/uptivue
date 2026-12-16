# ADR-0001: Approved engineering foundation

Status: accepted by owner through sequential decisions, recorded 2026-12-09.

1. Android 13 minimum (API 33); no legacy edition.
2. Kotlin-First, Native-Ready, Evidence-Driven Optimization.
3. Jetpack Compose + own Design System based on Material 3.
4. Pragmatic Modular Clean Architecture + MVVM + Unidirectional Data Flow.
5. Hilt + KSP.
6. Kotlin Coroutines + Flow + Structured Concurrency + reliable event processing and overload control.
7. Room / SQLite + Proto DataStore + Android Keystore + Append-Only Evidence Store + Tiered Retention + Data Minimization.
8. Adaptive Hybrid Monitoring Architecture + Event-Driven First + Adaptive Scheduling + Self-Monitoring + Coverage Transparency + Graceful Degradation.
9. Platform-First + Least Privilege + Progressive Permission Model + Optional Advanced Diagnostics + Capability-Based Monitoring.
10. OkHttp + Android Framework Networking + Passive-First Network Observability + Adaptive Active Probing + IPv4/IPv6 Support + GMS Independence + Zero Mandatory Infrastructure.
11. Hybrid Deterministic & Statistical Analytical Engine + Personal Adaptive Baselines + Declarative Reliability Contracts + Evidence-Based Correlation + Context-Aware Anomaly Detection + Explainable Diagnostics + False Positive Control.
12. Resource-Efficiency by Design + Adaptive Resource Governor + Performance Budgeting + Measurement-Driven Optimization + Performance Regression Testing.
13. Modern Android First + Stable-First Toolchain + Dependency Minimalism + Reproducible Build Strategy + AAB-First Distribution + 16 KB Compatibility. API 37 target/compile, JDK 21 LTS, ARM64 mandatory, x86-64 support; RuStore first, Google Play second, GitHub Releases additional.
14. Secure-by-Design CI/CD + Software Supply Chain Security + Protected Integration + Automated Quality Gates + Risk-Based Security Review (mandatory independent assurance per ADR-0008) + Full Repository Audits + Evidence-Based Release Engineering.
15. Evidence-Driven Testing + Ground-Truth Validation + Real-Device Verification + Fault-Injection Testing + Long-Running Stability Testing + Diagnostic Accuracy & Coverage Verification + Mandatory Release Acceptance Gates.
16. Product name Uptivue; existing repository renamed preserving identity.

Rationale: prioritize useful, explainable and trustworthy personal reliability monitoring with bounded resource use and no mandatory infrastructure. Prefer standard Android APIs and simple stable tooling; expand only after evidence supports the need.

Detailed requirements in root documents. Numerical performance/coverage targets are initial engineering targets, not validated results. Proposed retention defaults and optional advanced diagnostics require validation; pending product decisions remain pending. No code or implementation approval implied.
