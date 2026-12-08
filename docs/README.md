# MUVI Documentation Index

**Project:** MUVI (One App. Every Media.)  
**Application ID:** `com.muvi.player` (proposed)  
**Phase:** Phase 0 — Research, Technical Feasibility & Architecture Planning (documentation only)  
**Status:** Planning complete pending approval gate  
**Date:** 2026-12-08

## Purpose

This directory contains the Phase 0 deliverables for MUVI, a proposed native Android multimedia platform combining a universal downloader, local video library/player, local/online-capable music platform, central media library, and settings under one dark Liquid Glass design system.

No application source code, dependency installation, Gradle changes, APK builds, or Phase 1 implementation were performed as part of Phase 0.

## Document Map

| Document | Purpose |
|---|---|
| [PRODUCT_VISION.md](./PRODUCT_VISION.md) | Product identity, goals, non-goals, and success criteria. |
| [PRODUCT_REQUIREMENTS.md](./PRODUCT_REQUIREMENTS.md) | Functional/non-functional requirements and constraints. |
| [FEATURE_SPECIFICATION.md](./FEATURE_SPECIFICATION.md) | Detailed feature specs and user journeys for all five sections. |
| [DESIGN.md](./DESIGN.md) | Dark Liquid Glass visual system, navigation, screen inventory, UI states. |
| [ARCHITECTURE.md](./ARCHITECTURE.md) | Modular Clean Architecture, module boundaries, data flow. |
| [DATABASE_DESIGN.md](./DATABASE_DESIGN.md) | Proposed Room schema, entities, indices, migrations. |
| [DOWNLOADER_ARCHITECTURE.md](./DOWNLOADER_ARCHITECTURE.md) | Source-adapter downloader design and job lifecycle. |
| [VIDEO_PLAYER_ARCHITECTURE.md](./VIDEO_PLAYER_ARCHITECTURE.md) | Video library/player design using Media3. |
| [MUSIC_PLAYER_ARCHITECTURE.md](./MUSIC_PLAYER_ARCHITECTURE.md) | Independent music platform and provider abstraction. |
| [MEDIA_LIBRARY_ARCHITECTURE.md](./MEDIA_LIBRARY_ARCHITECTURE.md) | Unified local media records and file management. |
| [DEPENDENCY_AND_LICENSE_AUDIT.md](./DEPENDENCY_AND_LICENSE_AUDIT.md) | Third-party dependency evaluation and license risks. |
| [PLATFORM_COMPATIBILITY.md](./PLATFORM_COMPATIBILITY.md) | Android version, permission, storage, and device constraints. |
| [SECURITY_AND_PRIVACY.md](./SECURITY_AND_PRIVACY.md) | Local-first privacy model and security controls. |
| [PERFORMANCE_STRATEGY.md](./PERFORMANCE_STRATEGY.md) | Performance targets, budgets, and measurement plan. |
| [TESTING_STRATEGY.md](./TESTING_STRATEGY.md) | Test layers, device matrix, and release gates. |
| [TECHNICAL_RISKS.md](./TECHNICAL_RISKS.md) | Risk register and mitigations. |
| [DEVELOPMENT_ROADMAP.md](./DEVELOPMENT_ROADMAP.md) | Phase-by-phase implementation plan and approval gates. |
| [PHASE_0_FINAL_REPORT.md](./PHASE_0_FINAL_REPORT.md) | Consolidated findings, decisions, unresolved items, final status. |

## Evidence Standard

Each major decision in these docs is tagged as:

- **Verified** — supported by official source/docs/license inspected during Phase 0.
- **Inferred** — reasonable engineering conclusion from verified facts; needs validation in implementation spike.
- **Unverified** — could not be confirmed from available evidence; requires further investigation.

## Primary Sources Inspected (Phase 0)

- AndroidLiquidGlass / Backdrop repo: https://github.com/Kyant0/AndroidLiquidGlass (README, LICENSE, build config, docs pages)
- Backdrop docs: https://kyant.gitbook.io/backdrop (Get started, Backdrops, Backdrop effects, FAQ)
- LastWave-native repo: https://github.com/Clash-Projects/LastWave-native (README, metadata; feature reference only)
- Android Media3: https://developer.android.com/media/media3 and linked pages (session control, supported formats)
- Android storage/permissions/background: https://developer.android.com/training/data-storage/shared/media, https://developer.android.com/about/versions/14/changes/partial-photo-video-access, https://developer.android.com/about/versions/14/changes/fgs-types-required
- youtubedl-android: https://github.com/yausername/youtubedl-android (README, license metadata)
- NewPipeExtractor: https://github.com/TeamNewPipe/NewPipeExtractor (README)

## Workspace Audit (Read-only)

- Workspace inspected: `D:\muvi` contained no project files at Phase 0 start (empty directory except `.git` absent; no Gradle/Android source).
- Existing project files touched/modified: **none**.
- Only `docs/` was created.

## Approval Gate

**STOP AFTER PHASE 0.** No Phase 1 work starts until the user explicitly says:

> "MUVI Phase 0 Approved. Start Phase 1."
