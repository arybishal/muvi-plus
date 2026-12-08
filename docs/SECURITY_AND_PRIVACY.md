# Security and Privacy

## 1. Principles

- **Local-first:** no mandatory account, no cloud sync in MVP.
- **Least privilege:** request permissions only when needed.
- **Transparency:** clear settings for network, downloads, cache, diagnostics.
- **No sensitive logging:** never log tokens, cookies, full signed URLs, or personal file contents.

## 2. Data Handling

| Data | Storage | Notes |
|---|---|---|
| Media metadata/playback history | Room local DB | user can clear |
| Settings | DataStore | local |
| Downloaded files | user-selected/app-managed storage | user controls |
| Provider tokens (future) | Android Keystore + encrypted storage | no plaintext |
| Logs | local diagnostics file/memory buffer | redacted, user-export only |

## 3. Network Security

- HTTPS preferred/required for provider APIs; HTTP only for explicit direct downloads when user supplies it (warn).
- Validate URL schemes (`http/https` only).
- Block private/local network targets by default (SSRF mitigation).
- Certificate validation via platform defaults; no custom trust-all.
- Timeouts/retry limits to avoid resource exhaustion.

## 4. Downloader Safety

- No DRM circumvention.
- No credential theft/cookie scraping features.
- Sanitize filenames and paths; prevent traversal.
- Enforce max filename length and safe characters.
- Verify content type/size when possible before writing.
- Use temp files then atomic move.

## 5. Permissions & Storage

- Use MediaStore/SAF scoped storage.
- Avoid `MANAGE_EXTERNAL_STORAGE` unless an exceptional future case is justified (not MVP).
- Handle partial photo/video access on Android 14+.

## 6. App Hardening

- Disable debug logs in release.
- WebView not planned; if added later, disable JS/file access by default.
- Exported components minimal; intent filters validated.
- Use FileProvider for sharing files.

## 7. Privacy Controls

Settings:
- Clear playback history
- Clear search history
- Clear cache
- Clear download history (records only / records+files choice)
- Diagnostics opt-in toggle

## 8. Compliance Notes

- Downloader feature must include user responsibility notice and comply with Google Play policies if distributed.
- Third-party extractor/provider terms may restrict use; feature flags/region/provider gating may be needed.

## 9. Open Risks

- youtubedl-android/NewPipeExtractor can introduce legal/distribution risk (GPL and source terms). Requires review before release.
