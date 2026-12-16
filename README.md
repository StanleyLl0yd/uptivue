![Uptivue — Reliability you can see.](assets/brand/banner.u-signal.en.svg)

# Uptivue

**English** · [Русский](README.ru.md)

**Reliability you can see.**

[![Android 13+ (target platform)](https://img.shields.io/badge/Android-13%2B-3DDC84?logo=android&logoColor=white)](COMPATIBILITY_MATRIX.md)
[![Kotlin-first](https://img.shields.io/badge/Kotlin-first-7F52FF?logo=kotlin&logoColor=white)](ARCHITECTURE.md)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](DESIGN.md)
[![Local-first](https://img.shields.io/badge/Privacy-local--first-287D74)](PRIVACY.md)
[![Project status](https://img.shields.io/badge/Status-M2%2FM3%20development-E0A336)](ROADMAP.md)
[![Source available](https://img.shields.io/badge/Source-available-2856B8)](LICENSING.md)
[![License: PolyForm Noncommercial 1.0.0](https://img.shields.io/badge/License-PolyForm%20Noncommercial%201.0.0-64748B)](LICENSE)
[![Monetization: no ads or subscriptions](https://img.shields.io/badge/Model-Free%20%2B%20Pro-087F76)](MONETIZATION.md)

**When your phone lets you down, wouldn't it be nice to know why?**

A message turns up an hour late. An app stops doing its job in the background. Everything works on Wi-Fi, but the moment you leave home, things get interesting.

Your phone may insist that everything is fine. Your experience says otherwise.

Uptivue is a personal reliability and observability tool for Android. The idea is to help you understand what's working, what's changed and what deserves a closer look — without turning your phone into a miniature data center.

## What we're building

- **Keep track of what should happen.** Set expectations for recurring events, deadlines or checks, and find out when they aren't met.
- **Spot unusual behavior.** Learn what's normal for your device rather than comparing it with an imaginary perfect smartphone.
- **Piece together the story.** Use a local timeline of observations to investigate problems and see which events might be related.
- **Find out whether a fix actually helped.** Compare results before and after a system update, a settings change or a troubleshooting step.
- **Know when the evidence runs out.** If Android prevents Uptivue from observing something, it should say so instead of giving you a reassuring green checkmark.

These are planned capabilities, not features available for download today.

## Your phone, your data

Uptivue is designed around local processing, minimal permissions and a small resource footprint. No mandatory account, cloud backend or Google Play services dependency is part of the design. Access to sensitive sources will be optional and explained before use.

It's not an antivirus, a RAM cleaner or an app that promises to make your battery last until next Tuesday. And it won't pretend to see inside other apps when Android doesn't allow it.

## Under the hood

The approved engineering direction is Android 13 and later, Kotlin, Jetpack Compose and a local analytical engine. The emphasis is on reproducible evidence, measurable reliability and real-device testing, not on collecting impressive-looking numbers.

## Where things stand

The engineering foundation (M1) is integrated. We're now developing the first usable workflows (M2/M3): explicit HTTPS checks, local history and recovery evidence, plus limited notification, scheduling and power diagnostics. Controlled Android 13 emulator tests have exercised these workflows on development candidates. Physical-device validation and the required integration reviews remain pending. There is no public installable release yet.

Curious about the details?

- [Product direction](PRODUCT.md) · [Features](FEATURES.md) · [User journeys](USER_SCENARIOS.md)
- [Roadmap](ROADMAP.md) · [Development strategy](DEVELOPMENT.md) · [Design](DESIGN.md)
- [Architecture](ARCHITECTURE.md) · [Evidence model](EVIDENCE_MODEL.md) · [Reliability capabilities](RELIABILITY_MATRIX.md)
- [Security](SECURITY.md) · [Privacy](PRIVACY.md) · [Performance](PERFORMANCE.md)
- [Testing](TESTING.md) · [Compatibility](COMPATIBILITY_MATRIX.md) · [Release criteria](RELEASE_CRITERIA.md)
- [Contributing](CONTRIBUTING.md) · [Agent instructions](AGENTS.md) · [Brand](BRAND.md) · [Project checkpoint](CHECKPOINT.md)
- [Engineering decisions](docs/adr/0001-engineering-foundation.md)

## Free to start. No monthly bill.

The plan is a useful free edition and an optional Pro upgrade you buy once. No ads, no subscriptions and no tracking. Paying extra should get you more tools, not more honest answers.

The source is available under [PolyForm Noncommercial 1.0.0](LICENSE), with [separate brand rights](LICENSING.md). It isn't an open-source license. Commercial use outside its terms requires permission. The [Free/Pro model](MONETIZATION.md) and [feature split](FEATURES.md#free--pro-allocation) are agreed. Free includes everyday monitoring, incident explanations and basic retesting; Pro adds deeper investigation, structured before-and-after tests and extra automation. Pricing, numerical limits and purchase availability are still to be worked out.
