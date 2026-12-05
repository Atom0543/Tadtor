# Product

<!-- impeccable:product-schema 1 -->

## Platform

adaptive

Windows desktop first (must be finished and polished before Android starts), then Android.

## Stack

Compose Multiplatform (Kotlin). Shared UI and logic in common code; only file I/O, image handling and FFmpeg calls are platform-specific. FFmpeg does the cutting, joining, audio extraction and video/audio export.

## Users

People the owner distributes the app to (not editing professionals). They want to do everyday cutting, joining, audio and picture work on their own computer or phone without learning a pro editor.

## Product Purpose

Tadtor ("ตัดต่อ") is one app for basic video, audio and image editing, plus a one-shot tool for putting cover art into music files. Success: a non-expert opens the app, starts a project, finishes the edit and exports without help.

## Positioning

Three project types (video / audio / image) live in one app and share work: a finished image project can be dropped into a video as a group and ungrouped into pieces. The cover tool finds covers exactly like LocalPod (iTunes country=TH first, then Deezer) and writes them into MP3 (ID3v2 APIC) and M4A (`covr`) without ever corrupting the file.

## Operating Context

- Opens straight onto "create project": new video / audio / image project, a button for the cover tool, and the list of past projects (open to continue, delete).
- Projects are saved and reopened; undo/redo everywhere.
- Cover tool is use-and-done: not saved as a project, not listed. Multiple files are walked one song at a time, and the user confirms before anything is written.
- Export: video 720p/1080p, frame rate, 16:9 / 9:16 / 1:1; audio MP3/WAV/M4A; image PNG (transparent allowed) / JPG.

## Capabilities and Constraints

- FFmpeg is installed by the user on Windows (the repo is published on GitHub, so binaries are not committed); the app finds it on PATH or lets the user point to it. On Android it comes from a maintained ffmpeg-kit fork as a dependency.
- Background removal runs offline with an on-device AI model; total app size must stay under 1.5 GB.
- Code style: `if / else if / else` only (no `when`); `Boolean` only for true two-state values, numeric codes otherwise; no unused code.
- Reference code: LocalPod `CoverTools.kt`, `CoverUi.kt`, `Crop.kt` (`Id3.withCover` reused as-is).
- Lower priority (can come later): clip speed, text in image projects.

## Brand Commitments

- Name: Tadtor.
- UI in Thai and English, switchable.
- Sibling of LocalPod (same author).

## Evidence on Hand

No screenshots, testimonials or user numbers exist; none should be invented.

## Product Principles

1. A non-editor must finish a job without a manual.
2. Never damage the user's files: write to a temp file, restore the original on failure.
3. Work moves between project types; nothing is trapped in one editor.
4. Desktop is done properly before mobile.
