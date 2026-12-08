# Technical Risks

| ID | Risk | Impact | Likelihood | Mitigation | Status |
|---|---|---|---|---|---|
| R1 | Backdrop effects (blur/lens) cause jank on low-end GPUs | High | Medium | Central wrappers, effect budgets, reduce-effects mode, disable lens < API 33 | Needs device validation |
| R2 | yt-dlp/NewPipeExtractor legal/ToS/Play policy issues | High | High | Direct-download MVP, adapter feature flags, legal review, no DRM/login bypass | Needs legal review |
| R3 | Extractor breakage due to upstream site changes | High | High | Adapter registry, graceful unsupported states, update mechanism, telemetry opt-in later | Open |
| R4 | youtubedl-android binary size/runtime complexity | Medium | High | Spike only; evaluate on-demand download; consider NewPipeExtractor for limited cases | Needs spike |
| R5 | Android scoped storage/permission complexity (API 33/34+) | Medium | Medium | MediaStore/SAF abstraction, permission UX states, device tests | Mitigated by design |
| R6 | FGS policy enforcement (Android 14+) blocks downloads/playback service | High | Medium | Correct manifest types/permissions, user-initiated flows, fallback to WorkManager where allowed | Needs implementation test |
| R7 | Codec incompatibility across devices (HEVC/AV1/ASS) | Medium | Medium | Media3 capability checks, clear errors, format fallback | Mitigated |
| R8 | Large library performance (scan/query/render) | Medium | Medium | Paging, indices, incremental scan, thumbnail caching | Mitigated by design |
| R9 | GPL dependency contamination | High | Medium | Keep GPL libs out of MVP; isolate behind optional adapters after legal decision | Open |
| R10 | Audio "bit-perfect/USB DAC" expectations not achievable | Medium | Medium | Mark as device-dependent research item; no MVP promise | Open |
| R11 | Background playback/download killed by OEM battery policies | Medium | High | Proper FGS/notifications, user guidance, resume support | Needs device testing |
| R12 | Feature creep across 5 modules | High | Medium | Strict MVP scope, phased roadmap, approval gates | Controlled by process |
