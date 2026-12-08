# Media Library Architecture

## 1. Purpose

Provide one central library for all MUVI-managed media: downloaded files, scanned local videos/music, imported files, and documents/other files visible to the app.

## 2. Unified Model

`MediaItem` is the canonical record. Feature views are filtered projections:
- Home recent downloads -> `source_type=DOWNLOAD`
- Video -> `media_type=VIDEO`
- Music -> `media_type=MUSIC/AUDIO`
- Library -> all types + file operations

## 3. Components

```mermaid
flowchart TD
  DL[Downloader] --> ML[MediaLibraryRepository]
  VS[VideoScanner] --> ML
  MS[MusicScanner] --> ML
  FO[FileObserver/Rescan] --> ML
  ML --> DB[(Room)]
  ML --> STORE[MediaStore/SAF]
  UI[Library/Video/Music/Home] --> UC[Use Cases] --> ML
```

## 4. Responsibilities

- **Ingest:** register downloaded/scanned/imported items.
- **Reconcile:** match scanned MediaStore items to existing DB records.
- **Enrich:** probe metadata (duration, codec, artwork) asynchronously.
- **Serve:** paged lists, search, filters, counts, storage stats.
- **Mutate:** rename/delete/move/copy/share/favorite with permission checks.

## 5. File Operations

| Operation | Local app-managed file | MediaStore item | SAF document |
|---|---|---|---|
| Rename | direct | MediaStore update where allowed | SAF rename |
| Delete | direct | RecoverableSecurityException flow on Android 10+ | SAF delete |
| Move/copy | stream copy | copy + update/delete with consent | SAF copy |
| Share | FileProvider/content URI | content URI | content URI |

Android 10+ scoped storage requires MediaStore/SAF and may require user consent for modifying other apps' files (verified: https://developer.android.com/training/data-storage/shared/media).

## 6. Scanning Strategy

- Initial scan: MediaStore query by collection.
- Incremental: compare `DATE_MODIFIED`/generation; full resync when MediaStore version changes.
- Manual rescan action in Settings/Library.
- Orphan cleanup: mark missing files unavailable; offer remove record.

## 7. Search & Indexing

- Room indices on title/display_name/type/date.
- FTS table optional for large libraries (post-MVP).
- Search scope: all library or current tab.

## 8. Storage Management

- Compute usage by type and by MUVI download folder.
- Cache categories: thumbnails, lyrics, extraction temp, network cache.
- Clear cache action preserves downloaded media unless explicitly selected.

## 9. Duplicate Detection (Advanced)

Heuristic pipeline:
1. same size + extension
2. same duration/title
3. optional hash (costly, background only)
Mark as "possible duplicate"; never auto-delete.

## 10. UX Requirements

- Unified details sheet: path/URI, size, duration, codec, date, source, play/open/share.
- Bulk select (later).
- Clear empty states per filter.
