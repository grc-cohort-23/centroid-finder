# Changelog

All notable changes to Centroid Finder. The backend (`onjamm/centroid-finder`) and frontend (`sabinMas/centroid-finder-frontend`) share one version number and keep the same release headings; each repo lists its own changes.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/). How releases work: [`docs/BRANCHING.md`](docs/BRANCHING.md).

## [Unreleased]

### Added
- `TrackingApp --mode cars [--confidence 0.4] [--line x1,y1,x2,y2]` (M2-B3): finds vehicles only (bicycle, car, motorcycle, bus, truck) with the same RF-DETR model and ByteTrack as the objects mode, and optionally counts how many tracks cross a line in each direction. New `Line` (the geometry), `LineCounter` (follows each track's center from frame to frame and counts a crossing only when the move passes through the line between its end points) and an optional `crossings` object in the summary JSON (`line`, `left_to_right`, `right_to_left`, `by_label`; left out without a line, so format version 1 readers are unaffected, see `docs/planning/tracksFormat.md`). The annotated video draws the line in yellow with the running totals. `--classes` is refused in this mode and `--line` in every other mode.
- `TrackingApp --mode animals [--confidence 0.4]` (M2-B4): finds animals only, with the same RF-DETR model, tracker and output as the objects mode. The classes are fixed to the ten COCO animals (bird, cat, dog, horse, sheep, cow, elephant, bear, zebra, giraffe; COCO has no insects, fish or reptiles), so `--classes` is refused in this mode (use `--mode objects --classes ...` for a list of your own). People, cars and everything else are never reported as animals, even when the model is unsure. The summary's `params` lists the classes and the confidence used.
- `TrackingApp --mode objects [--classes person,car] [--confidence 0.4]` (M2-B1): finds everyday objects (the 80 COCO classes) with RF-DETR Nano run through ONNX Runtime, and tracks them with ByteTrack. New `OnnxObjectDetector` (the model's input and output were checked on the exported file and against Roboflow's own `predict`), `CocoClasses` (category ids to names; the model's 91 columns use the original COCO ids with gaps) and a class filter that only lets the asked-for classes compete. New dependency `com.microsoft.onnxruntime:onnxruntime` 1.32.0 (MIT, adds about 53 MB to the JAR). The model file `rfdetr-nano.onnx` is not committed; it goes in `processor/models/`. A missing model or native library exits with code 7, like the faces mode. On Windows the JDK's old bundled `msvcp140.dll` crashes ONNX Runtime at startup, so use Linux or Docker for this mode (the tests that load the model skip themselves on Windows).
- `TrackingApp --annotated <video.mp4>` (M2-B5): also writes a video of the sampled frames with a box and a `label #id` on every track, as H.264 MP4 that plays in a browser, and names it in the summary's `annotated_video` field (still `null` without the flag, so the summary format is unchanged). New `AnnotatedVideoWriter` (draws and encodes), `FrameListener` (the sampling loop hands each sampled frame to it via `SamplingVideoGroupFinder.trackFrames(listener)`) and `OutputWriteException` (a write failure exits with code 6). The video has one frame per sampled frame, played at the sampling rate, so at the default 10 fps it lasts as long as the original but is a preview, not a copy.
- `server/lib/jobRunner.js` and `server/routes/process.js`: every mode job now passes `--annotated <jobId>.annotated.mp4` to `TrackingApp`, and the job result gains an `annotated` field: the served path `/results/<jobId>.annotated.mp4` when the file was written, or `null` when it was not (it is only skipped when no frame was sampled). Jobs without a mode (`VideoSummaryApp`) are unchanged, and `tracks` and `summary` keep their shape, so existing readers of the result still work.
- `server/routes/process.js`, `server/lib/jobRunner.js`, `server/lib/modes.js`, `server/lib/validate.js`: the objects mode is now runnable through the API (M2-B1 server side). `POST /process/:filename?mode=objects` takes optional `classes` (comma-separated COCO names, for example `person,traffic light`) and `confidence` (greater than 0, at most 1) and passes them to `TrackingApp` as `--classes` and `--confidence`; a bad value is a 400 and starts no job. The mode appears in `GET /api/modes` (behind the `modes` flag) with `classes` and `confidence` params. Other modes and jobs without a mode are unchanged.
- `server/routes/process.js`, `server/lib/jobRunner.js`, `server/lib/modes.js`, `server/lib/validate.js`: the cars mode is now runnable through the API (M2-B3 server side). `POST /process/:filename?mode=cars` takes optional `confidence` (greater than 0, at most 1) and `line` (`x1,y1,x2,y2` whole numbers with two different points); bad values are a 400. The mode appears in `GET /api/modes` with `confidence` and `line` params. `--line` is forwarded to TrackingApp when given; without it no crossings are counted.
- `server/routes/process.js`, `server/lib/jobRunner.js`, `server/lib/modes.js`: the animals mode is now runnable through the API (M2-B4 server side). `POST /process/:filename?mode=animals` takes an optional `confidence` parameter (greater than 0, at most 1) and passes it to `TrackingApp` as `--confidence`; a bad value is a 400. The mode appears in `GET /api/modes` with a `confidence` param only (no `classes` — the class list is fixed in the processor). Other modes are unchanged.
- `server/lib/validate.js`: `classes` for the objects mode is now checked against the 80 COCO class names (`COCO_CLASS_NAMES`, kept in step with `CocoClasses.java`), matching the way the processor matches them (trimmed, any case, underscore or hyphen as a space). An unknown name such as `dragon` is an immediate 400 instead of a job that starts and then fails.

### Changed
- `TASKS-next.md` and `docs/planning/nextBacklog.md`: the LiDAR Phase 0 tasks (D-M1, D-B1, D-B2, D-B3, D-B4) moved from `v0.7.0` to `v0.8.0`. They wait on Mason's iPhone sample clips and on the depth bundle reader, so `v0.7.0` ships without LiDAR.

### Fixed
- `processor/src/main/java/FrameRotation.java` and `FfmpegVideoFrameGrabber.java`: clips that carry a display rotation (iPhone portrait clips do) were processed sideways. JavaCV reports the rotation but does not apply it, so every mode saw a 1920x1080 landscape frame for a clip the thumbnail and browser show as 1080x1920, and tracked coordinates did not match the frame the user picked a color or box from. Each frame is now turned upright before it reaches any mode. Clips without a rotation are unchanged.
- `GET /videos/:filename` now returns a `404 { error }` JSON response for a file that does not exist, instead of falling through to the SPA fallback and returning the app's HTML page. This was causing `<video>` elements and `fetch()` callers to receive HTML silently.

## [0.7.0] - 2026-12-04

Multi-mode tracking, phase 1: the backend can now track by color (as before), by motion, by faces and by a box drawn on the first frame, and writes a tracks CSV and summary JSON for the new modes. Not in this release: any feature flag that is still off (`modes` is the one the demo needs; the ByteTrack tracker is built and tested but not used by a mode yet).

### Added
- `KalmanBox`: 8-state constant-velocity Kalman filter for a bounding box; designed to be reused by the 3D tracker (D-B8).
- `ByteTrackTracker`: multi-object tracker implementing the ByteTrack algorithm — Kalman-filter predictions plus greedy two-pass IoU matching (high-confidence detections first, then low-confidence detections against unmatched tracks).
- `CHANGELOG.md`, `docs/BRANCHING.md` and the shared `CLAUDE.md`: branching, release and versioning policy for both partners and their agents.
- `Dockerfile` and `.dockerignore`: one container that builds the JAR and serves both the API and a pre-built frontend from Express with an SPA fallback.
- `server/lib/features.js`: `isEnabled(name)` and `parseFeatureFlags(raw)` read feature flags from the `FEATURES` env var (comma-separated, case-insensitive).
- `TrackingApp`: a second command-line app with named flags (`--input`, `--output`, `--summary`, `--mode`, `--color`, `--threshold`, `--fps`) that writes the tracks CSV and summary JSON from `docs/planning/tracksFormat.md`; exit code 7 is reserved for a missing model. `VideoSummaryApp` and its CSV are unchanged.
- `ClickDetector` and `--mode click` for `TrackingApp`: tracks the object inside a bounding box drawn on the first frame using OpenCV CSRT; `--box x,y,w,h` replaces `--color`/`--threshold` for this mode.
- `docs/deploy.md`: hosting guide covering local Docker, Cloudflare Quick Tunnel and Hugging Face Spaces.
- `server/lib/modes.js`: mode catalog with `getModes()` and `getMode(id)`; `GET /api/modes` returns the catalog (hidden behind the `modes` feature flag).
- Motion mode in `TrackingApp` (`--mode motion`, no other flags): finds moving objects with OpenCV's MOG2 background subtractor (already bundled with JavaCV) and follows them with a new `IouTracker`, so each moving object gets its own track id.
- `POST /process` accepts an optional `mode` query param (behind the `modes` flag); `mode=color` works like today; `mode=click` takes a `box=x,y,w,h` param instead of `targetColor`/`threshold`. Jobs store their mode; results for modes are `{ tracks, summary }` objects.
- `YuNetFaceDetector` (OpenCV `FaceDetectorYN`, MIT-licensed YuNet model) and `processor/scripts/download-models.sh`, which downloads the model into `processor/models/` and checks its SHA-256. The model is never committed. CI and the Docker image run the script. `TrackingApp --mode faces` uses it (no other flags; exit code 7 when the model is missing), and `POST /process?mode=faces` is accepted.

### Changed
- CI now also runs on pull requests into and pushes to the `next` integration branch.

### Fixed
- `TrackingApp` reports OpenCV native libraries that will not load as one readable stderr line and exit code 7 (the same code as a missing model), instead of dying with an uncaught error and exit code 1, which is the "usage" code.
- The server creates its `videos/` folder on start, like `results/` and `jobs/`. On a fresh clone with no `.env`, `GET /api/videos` answered 500 "Error reading video directory" and uploads had nowhere to go.
- The sampler no longer skips frames that are exactly on schedule because of a floating-point rounding error (visible at 10 frames per second, where a third of the frames were dropped).

## Before v0.6.0

Waves 1 to 5 of the class project (refactoring, tests, error handling, documentation) and most of Wave 6 (polish and new features) were merged before this changelog existed. The full list is the merged pull requests on GitHub, each titled with its category. `v0.6.0` will be the first tagged release: the finished Wave 6 app.
