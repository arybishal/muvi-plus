# Development Roadmap

## Phase 0 — Research & Planning (Current)
**Objective:** verify feasibility and produce architecture/design/spec docs.  
**Features:** none implemented.  
**Deliverables:** all docs in `docs/`.  
**Testing:** N/A (documentation audit only).  
**Acceptance:** docs complete, evidence-based, risks/open questions listed.  
**Risks:** unverified external behaviors.  
**Completion:** explicit approval gate.

## Phase 1 — Foundation & Design System
**Objective:** create Android project skeleton, modules, navigation shell, dark glass design system.  
**Features:** 5-tab shell, Backdrop wrappers, theme tokens, settings scaffold.  
**Dependencies:** Phase 0 approval; AGP/Kotlin/Compose/Backdrop versions verified.  
**Deliverables:** buildable app, module structure, base UI components.  
**Testing:** unit tests for core utils; Compose nav smoke tests.  
**Acceptance:** app launches to 5 tabs with consistent glass UI and no feature logic.  
**Risks:** Backdrop rendering/perf on low-end.  
**Completion:** CI build passes; UI review approved.

## Phase 2 — Core Media Infrastructure
**Objective:** Room/DataStore/MediaStore scanning foundation and permission flows.  
**Features:** local video/audio scan, library repository, permissions UX.  
**Dependencies:** Phase 1.  
**Deliverables:** DB schema v1, scanners, repository interfaces/impls.  
**Testing:** DB migration/unit tests, scanner mapping tests, permission UI tests.  
**Acceptance:** local videos/music appear in lists on test device.  
**Risks:** scoped storage edge cases.  
**Completion:** scan + list stable.

## Phase 3 — Video MVP
**Objective:** local video browsing and playback.  
**Features:** folders/movies/series basic, player, resume, subtitles/audio tracks.  
**Dependencies:** Phase 2, Media3.  
**Deliverables:** video feature module, player service/controller.  
**Testing:** playback instrumentation, resume tests, format smoke tests.  
**Acceptance:** local file plays reliably with resume and track selection.  
**Risks:** codec/OEM differences.  
**Completion:** video MVP acceptance passed.

## Phase 4 — Music MVP
**Objective:** local music playback platform.  
**Features:** songs/albums/artists/playlists, queue, now playing, background playback/notification.  
**Dependencies:** Phase 2, Media3 session.  
**Deliverables:** music feature + MediaSessionService.  
**Testing:** queue/session/background/audio-focus tests.  
**Acceptance:** background playback and controls work across matrix.  
**Risks:** OEM background restrictions.  
**Completion:** music MVP acceptance passed.

## Phase 5 — Downloader MVP
**Objective:** direct URL download manager with library sync.  
**Features:** URL input, direct HTTP download, queue/progress/pause/resume/cancel, notifications, recent downloads.  
**Dependencies:** Phase 1/2, network/storage.  
**Deliverables:** downloader module, FGS worker, library registration.  
**Testing:** download integration tests, process death/resume tests.  
**Acceptance:** direct download completes in background and is playable.  
**Risks:** FGS policy/storage edge cases.  
**Completion:** downloader MVP acceptance passed.

## Phase 6 — Library & Settings Integration
**Objective:** unify management and polish cross-module UX.  
**Features:** unified library views, file actions, storage info, settings wiring.  
**Dependencies:** Phases 3-5.  
**Deliverables:** library module, settings persistence, diagnostics.  
**Testing:** file operation tests, settings persistence tests.  
**Acceptance:** end-to-end download->library->play flow works.  
**Risks:** MediaStore delete/rename consent flows.  
**Completion:** MVP release candidate.

## Phase 7 — Advanced (Post-MVP)
**Objective:** advanced features behind flags.  
**Features:** extractor adapters spike, HLS/DASH, lyrics, EQ, playlist downloads, online provider integration (compliant).  
**Dependencies:** MVP stable, legal review.  
**Deliverables:** flagged modules/adapters.  
**Testing:** adapter conformance, perf/regression suites.  
**Acceptance:** each feature passes its own gate.  
**Risks:** legal/maintenance.  
**Completion:** per-feature signoff.

## MVP Scope (Recommended)

Include: Phases 1-6 with direct HTTP downloader, local video/music playback, unified library, dark glass UI.  
Exclude from MVP: yt-dlp/NewPipeExtractor production integration, online music streaming, parametric EQ/AutoEQ, USB DAC bit-perfect claims, cloud sync.
