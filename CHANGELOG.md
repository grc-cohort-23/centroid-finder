# Changelog

All notable changes to Centroid Finder. The backend (`onjamm/centroid-finder`) and frontend (`sabinMas/centroid-finder-frontend`) share one version number and keep the same release headings; each repo lists its own changes.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/). How releases work: [`docs/BRANCHING.md`](docs/BRANCHING.md).

## [Unreleased]

### Added
- `Dockerfile` and `.dockerignore`: one container that builds the processor JAR and serves the API plus a pre-built frontend (copied into `frontend-dist/`) from Express. The image runs as uid 1000 so it can write uploads and results on Hugging Face Spaces.
- `CHANGELOG.md`, `docs/BRANCHING.md` and the shared `CLAUDE.md`: branching, release and versioning policy for both partners and their agents.

### Changed
- The server serves `frontend-dist/` (with a React Router fallback to `index.html`) when that folder exists; without it, the API behaves as before.
- CI now also runs on pull requests into and pushes to the `next` integration branch.

## Before v0.6.0

Waves 1 to 5 of the class project (refactoring, tests, error handling, documentation) and most of Wave 6 (polish and new features) were merged before this changelog existed. The full list is the merged pull requests on GitHub, each titled with its category. `v0.6.0` will be the first tagged release: the finished Wave 6 app.
