# AI documentation — IncognitAll

This directory is the **single source of truth** for repository-wide coding instructions. `AGENTS.md`, `CLAUDE.md`, and `.github/copilot-instructions.md` are discovery files only. A tool's own higher-priority instructions still apply.

## Read for every implementation task

1. [Project guide](PROJECT_GUIDE.md) — current stack, repository map, precedence, workflow, and known drift.
2. [Architecture and data](ARCHITECTURE.md) — boundaries, dependency injection, repositories, coroutines, and browser engine.
3. [Quality and privacy](QUALITY_AND_PRIVACY.md) — tests, KDoc, security, and prohibited patterns.

## Read when relevant

- [UI and navigation](UI_AND_NAVIGATION.md) for ViewModels, Compose, routes, strings, and visual components.
- [CoreUI usage](CoreUI-Usage.md), especially sections 8–14, before changing CoreUI state management, navigation, or scaffolds. It is an API reference; check the installed library and existing code if an example differs.
- [Theme guide](THEME_GUIDE.md) for colors and typography. Check current theme source before copying values from the guide.

## Other documentation

- [Roadmap](../../ROADMAP.md) states the privacy promise, the protection modes, and the planned work.
- [Releasing](../RELEASING.md) describes signing, the release workflow, and its secrets.
- [Project README](../../README.md) presents the app: features, protection levels, limits and build.
- [Content blocking](../CONTENT_BLOCKING.md) describes the built-in extension, its messages, and popup and redirect blocking.

When guidance conflicts with current implementation, inspect the relevant code and report the drift. Do not silently rewrite unrelated code to match a document. Update this directory when a deliberate architectural change makes a rule obsolete.
