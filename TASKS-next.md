# Task Plan: next implementation (v0.7.0 to v0.9.0)

Written 2026-12-03. Same file in both repos (`onjamm/centroid-finder` and `sabinMas/centroid-finder-frontend`), on the `next` branch. Change both together.

This is the owner-by-owner task list for everything after Wave 6. It assigns the tasks from [`docs/planning/nextBacklog.md`](docs/planning/nextBacklog.md) (which has the reasoning, release map and feature flags) to **Mason (`sabinMas`)**, **Drew (`onjamm`)**, or the **moderator list** (left open on purpose for Mason and Claude to decide in the project chat).

Why a separate file: `TASKS.md` is still the live Wave 6 plan on `main`, and Wave 6 PRs keep editing it. Keeping this file separate means merging `main` into `next` never conflicts. When `v0.7.0` releases, this file replaces `TASKS.md`.

---

## Section 0: Rules for every task

The full rules are in `CLAUDE.md` (sections 2 and 3) and `docs/BRANCHING.md`. The ones that matter most here:

1. **One task = one branch = one PR into `next`.** Use the branch name given. Set the PR's base to **`next`**, not `main`.
   ```sh
   git fetch origin
   git checkout -b <branch-name> origin/next
   ```
2. **PR title = the title given**, category first. Description: what changed, why, how you tested it (exact commands), "Noticed, not fixed".
3. **Commits:** no `AI Used` prefix needed (Mason, 2026-12-03). Your human is the author, the partner is the `Co-authored-by:` trailer.
4. **Review and merge by the partner:** the other partner reviews, approves (LGTM) and merges; nobody approves or merges their own PR. Drew merges Mason's PRs, Mason merges Drew's. Feature PRs into `next` are squash-merged.
5. **Behind a flag until it's demoable.** New routes, pages and modes are off unless their flag is in `FEATURES` / `VITE_FEATURES` (flag names in `nextBacklog.md`). Until N-0 lands, don't link unfinished UI from anywhere.
6. **Backend first.** When a frontend task depends on a backend task, the backend PR merges into `next` first. The "Depends on" column is a hard gate: don't open a PR whose dependency hasn't merged (a draft PR is fine).
7. **Merge `origin/next` into your branch** after every PR that lands on `next`.
8. **Add a `CHANGELOG.md` line** under `Unreleased` for every behavior change.
9. **Files:** a task may touch the files its description implies plus their tests. If it needs a file another open branch is editing, ask your human (and the partner) first. A file a task creates belongs to that task's owner until the release.
10. **Picking up a moderator task:** ask in the project chat first. Once Mason assigns it, move its row into your section in both repos in your next PR.

## Section 1: At a glance

| Release | Mason | Drew | Moderator (unassigned) |
|---|---|---|---|
| Foundation (start of `v0.7.0`) | N-0b, N-3 | N-0a, N-1, N-2 | |
| `v0.7.0` Multi-Mode Phase 1 + LiDAR Phase 0 | M1-B1, M1-B2, M1-B5, M1-B7, M1-F4, D-M1, D-B1, D-B3, D-B4 | M1-B3, M1-B4, M1-B6, M1-F1, M1-F2, M1-F3, D-B2 | M1-D1 |
| `v0.8.0` Multi-Mode Phase 2 + LiDAR Phases 1 and 2 | M2-B1, M2-B3, M2-B4, M2-B5, M2-F3, M2-F4, D-B6, D-B9, D-F2 | M2-B2, M2-B6, M2-F1, M2-F2, D-B5, D-B7, D-B8, D-H1, D-F1, D-F3 | M2-B7, M2-F5 |
| `v0.9.0` stretch | | | all M3-*, D-A1 to D-A3 |
| Ideas | | | I-1 to I-9 |
| **Count** | **20** | **20** | **13 tasks + 9 ideas** |

Split used: Mason mostly owns the Java processor (detectors, models, depth math) and the frontend's `src/lib/` (flags, WebGPU, Live mode); Drew mostly owns the server (routes, catalog, jobs, Docker), the frontend pages and components, and the trackers. That keeps the Wave 6 ownership lanes from `CLAUDE.md` section 7, with a few processor tasks (M1-B6, M2-B2, D-B2, D-B8) given to Drew to even the load.

## Section 2: Cross-repo gates (merge order)

| Before this can start or merge | This must be merged into `next` |
|---|---|
| Any new flag-guarded route or page | N-0a (backend) and N-0b (frontend) |
| M1-B1 and every mode | M1-D1 (the agreed tracks CSV/JSON format) |
| M1-F1 gallery | M1-B3 `GET /api/modes` |
| M1-F3 track results | M1-B4 `/process` with `mode` |
| M1-F4 WebGPU Faces preview | M1-B7 (YuNet model and download script) |
| M2-F1 preview boxes | M2-B6 `/preview` (or M1-F4 for the in-browser path) |
| D-B5 captures upload | `v0.6.0` session ids (Wave 6 on `main`, merged into `next`) |
| D-F1 Captures page | D-B5 |
| D-F2 3D viewer | D-B9 `cloud.ply` route |
| Releasing `v0.7.0` | demo checklist in `docs/BRANCHING.md` passes on `next` of both repos |

---

## Section 3: Mason's tasks (`sabinMas`)

Order within each release is the suggested working order.

### Foundation

| ID | Repo | PR title | Branch | Depends on |
|---|---|---|---|---|
| N-0b | F | `Feature: feature flags read from VITE_FEATURES` | `feature/feature-flags` | none |
| N-3 | B+F | `Tests: Java and JS color pipelines produce the same CSV on ball.mp4` | `tests/java-js-parity` | none |

- **N-0b:** one helper in `src/lib/featureFlags.js` (`isEnabled(name)`), reading a comma-separated `VITE_FEATURES`; unit tests; documented in `.env.example` if the frontend has one, otherwise in `docs/CODE-MAP.md`.
- **N-3:** backend: commit the expected `ball.mp4` CSV as a fixture (the end-to-end test already produces it). Frontend: a unit test that runs `src/lib/centroid/` on the same sampled frames and compares within 1 px. If the frames can't be decoded in plain Node, compare on a few extracted PNG frames committed as fixtures instead. Ask Drew before touching the CI workflow.

### `v0.7.0`: Multi-Mode Phase 1 and LiDAR Phase 0

| ID | Repo | PR title | Branch | Depends on |
|---|---|---|---|---|
| M1-B1 | B | `Refactoring: Detector and Tracker interfaces, with today's color pipeline as ColorDetector and SingleTargetTracker` | `refactoring/detector-tracker-interfaces` | M1-D1 |
| M1-B2 | B | `Feature: TrackingApp CLI with named flags, tracks CSV, summary JSON and exit code 7` | `feature/tracking-app-cli` | M1-B1 |
| M1-B5 | B | `Feature: Motion mode (OpenCV MOG2) with an IoU tracker` | `feature/motion-mode` | M1-B2 |
| M1-B7 | B | `Feature: Faces mode (YuNet via OpenCV FaceDetectorYN) and a model download script` | `feature/faces-mode` | M1-B2 |
| M1-F4 | F | `Feature: WebGPU preview of Faces on the thumbnail (onnxruntime-web, WASM fallback)` | `feature/webgpu-faces-preview` | M1-B7, N-0b |
| D-M1 | M | Record 3 sample clips with Stray Scanner on the iPhone 14 Pro and measure true distances (no PR) | | none |
| D-B1 | B | `Documentation: depth session bundle spec in docs/planning/depthBundle.md` | `docs/depth-bundle-spec` | D-M1 |
| D-B3 | B | `Feature: DepthProjector turns a 2D centroid plus mask into a world-space 3D point` | `feature/depth-projector` | D-B2 |
| D-B4 | B | `Tests: 3D centroid matches tape-measured distance on the sample bundles` | `tests/depth-projector-accuracy` | D-B3 |

- **M1-B1:** no behavior change. `VideoSummaryApp` output on `ball.mp4` must stay byte-identical; prove it with the existing end-to-end test.
- **M1-B2:** `VideoSummaryApp` keeps its positional args. Detection modes default to about 10 fps sampling.
- **M1-B7:** model files are downloaded by a script (`processor/scripts/` or similar), never committed; note YuNet's license (MIT) in the catalog entry.
- **M1-F4:** needs Mason's OK for the new `onnxruntime-web` dependency (MIT). Behind the `webgpu` flag.
- **D-M1:** Mason has the iPhone 14 Pro. Keep each clip under about 20 s so the sample bundles stay small enough to commit (or store them as a release asset if not).

### `v0.8.0`: Multi-Mode Phase 2 and LiDAR Phases 1 and 2

| ID | Repo | PR title | Branch | Depends on |
|---|---|---|---|---|
| M2-B1 | B | `Feature: ONNX Runtime Java and RF-DETR Nano for the Objects mode with a class filter` | `feature/objects-mode-rfdetr` | M1-B4 |
| M2-B3 | B | `Feature: Cars mode with counts and a crossing line` | `feature/cars-mode` | M2-B1, M2-B2 |
| M2-B4 | B | `Feature: Animals and birds mode (RF-DETR filtered classes)` | `feature/animals-mode` | M2-B1, M2-B2 |
| M2-B5 | B | `Feature: annotated MP4 with boxes and ids` | `feature/annotated-video` | M2-B2 |
| D-B6 | B | `Feature: depth3d mode in the processor writes tracks3d.csv and summary.json` | `feature/depth3d-mode` | D-B3 |
| D-B9 | B | `Feature: downsampled cloud.ply per keyframe and GET route to fetch it` | `feature/point-cloud-output` | D-B6 |
| M2-F3 | F | `Feature: full jobs in the browser with WebGPU, uploading the CSV and JSON as a finished job` | `feature/browser-jobs-webgpu` | M1-F4 |
| M2-F4 | F | `Feature: Live mode from the camera (overlay, record, counters, event log)` | `feature/live-mode` | M2-F3 |
| D-F2 | F | `Feature: point cloud viewer with React Three Fiber, 3D track and camera path` | `feature/point-cloud-viewer` | D-B9, D-F1 |

- **M2-B1:** new dependency `onnxruntime` (Java, MIT); ask first. RF-DETR weights are Apache 2.0; download by script.
- **M2-F3:** the server needs a small "accept a finished job" route; coordinate with Drew, who owns `server/routes/`, and let him add it or approve you adding it.
- **M2-F4:** behind the `live` flag. Creates a new page; Drew reviews the page against the app's layout and theme.
- **D-B9:** the route lives in `server/routes/`; agree with Drew who writes it (default: Mason, reviewed by Drew).
- **D-F2:** new dependencies `three`, `@react-three/fiber`, `@react-three/drei` (all MIT); ask first.

---

## Section 4: Drew's tasks (`onjamm`)

### Foundation

| ID | Repo | PR title | Branch | Depends on |
|---|---|---|---|---|
| N-0a | B | `Feature: feature flags read from FEATURES` | `feature/feature-flags` | none |
| N-1 | B | `Other: one Docker container that builds the JAR and the frontend and serves both from Express` | `other/docker-container` | `v0.6.0` merged into `next` |
| N-2 | B | `Documentation: hosting guide (local, Cloudflare quick tunnel, Hugging Face Space)` | `docs/hosting-guide` | N-1 |

- **N-0a:** `FEATURES` parsed once in `server/config.js` into a set; a tiny `isEnabled(name)` in `server/lib/`; tests; `.env.example` entry. Same flag names as N-0b.
- **N-1:** this is the parked B-H1 from `TASKS.md`. One Dockerfile: Java 21, Node 20+, ffmpeg; builds the JAR; copies a built frontend (`npm run build` output) and serves it with `express.static` plus an SPA fallback. Starts with no `.env`.
- **N-2:** `docs/deploy.md`. Covers the LiDAR plan's hosting table too, so D-H1 only adds the bundle-upload part.

### `v0.7.0`: Multi-Mode Phase 1 and LiDAR Phase 0

| ID | Repo | PR title | Branch | Depends on |
|---|---|---|---|---|
| M1-B3 | B | `Feature: mode catalog (server/lib/modes.js) and GET /api/modes` | `feature/mode-catalog` | N-0a |
| M1-B4 | B | `Feature: /process accepts mode and params; jobRunner builds args per mode; jobs store mode` | `feature/process-mode-param` | M1-B2, M1-B3 |
| M1-B6 | B | `Feature: Click to track mode (OpenCV CSRT) from a box on the first frame` | `feature/click-to-track-mode` | M1-B2 |
| D-B2 | B | `Feature: DepthBundleReader reads meta, frames.csv, intrinsics, depth and confidence PNGs` | `feature/depth-bundle-reader` | D-B1 |
| M1-F1 | F | `Feature: mode gallery built from GET /api/modes; Color keeps the picker and slider` | `feature/mode-gallery` | M1-B3, N-0b |
| M1-F2 | F | `Feature: settings panels for Motion, Click to track (draw a box) and Faces` | `feature/mode-settings` | M1-F1 |
| M1-F3 | F | `Feature: results list tracks and counts per label; exports per track` | `feature/track-results` | M1-B4 |

- **M1-B3:** catalog entries carry id, name, one-line description, speed badge, `experimental`, license, and the params each mode accepts with validation rules. The route is hidden while the `modes` flag is off.
- **M1-B4:** a request with no `mode` must behave exactly as today (same JAR args, same CSV). Tests for both paths with the injected `spawnFn`.
- **M1-B6:** a processor task in Mason's lane, assigned to Drew to balance the load; Mason reviews.
- **M1-F1:** the Color mode card opens today's picker and slider unchanged. Hidden while `modes` is off.
- **M1-F2:** "Click to track" lets the user drag a box on the thumbnail; Faces has a "blur faces in the output" toggle (wired up later in M3-B6).

### `v0.8.0`: Multi-Mode Phase 2 and LiDAR Phases 1 and 2

| ID | Repo | PR title | Branch | Depends on |
|---|---|---|---|---|
| M2-B2 | B | `Feature: ByteTrack tracker (Kalman filter and two-pass IoU matching)` | `feature/bytetrack` | M1-B2 |
| M2-B6 | B | `Feature: POST /preview/:filename?mode= detects on one frame` | `feature/server-preview` | M2-B1 |
| D-B5 | B | `Feature: POST /api/captures uploads and validates a bundle zip` | `feature/captures-upload` | D-B1, `v0.6.0` session ids |
| D-B7 | B | `Feature: jobRunner and mode catalog run depth3d jobs for a capture` | `feature/depth3d-jobs` | D-B5, D-B6 |
| D-B8 | B | `Feature: 3D tracker with Kalman smoothing and speed in m/s` | `feature/tracker-3d` | D-B6, M2-B2 |
| D-H1 | B | `Documentation: phone demo hosting and chunked bundle upload` | `docs/phone-demo-hosting` | D-B5, N-2 |
| M2-F1 | F | `Feature: boxes drawn on the preview for model modes` | `feature/preview-boxes` | M2-B6 or M1-F4 |
| M2-F2 | F | `Feature: results player with boxes and ids synced to the CSV` | `feature/results-player` | M1-F3 |
| D-F1 | F | `Feature: Captures page with bundle upload and capture list` | `feature/captures-page` | D-B5 |
| D-F3 | F | `Feature: video scrubber synced to the 3D viewer, distance and speed chart` | `feature/depth-scrubber-chart` | D-F2 |

- **M2-B2:** written in Java with no new dependency. Reuse its Kalman filter in D-B8.
- **D-B5:** checks size, `meta.json` version, matching frame counts and zip paths (no `..`, no absolute paths). The upload size limit for bundles is separate from `MAX_UPLOAD_MB`. Behind the `depth3d` flag.
- **D-F1, D-F3:** behind the `depth3d` flag.

---

## Section 5: Moderator list (unassigned on purpose)

Mason and Claude decide these in the project chat. Each has the reason it's open.

| ID | Repo | PR title | Why it's unassigned |
|---|---|---|---|
| M1-D1 | B+F | `Documentation: tracks CSV and summary JSON format agreed for all modes` | Both humans must agree the format before M1-B1; draft it together in the chat, then either agent commits it. |
| M2-B7 | B | `Performance: pick CUDA or OpenCL when present, record the backend and progress in the job` | Waits on the decision about which demo machine and GPU we use. |
| M2-F5 | F | `Feature: compare two modes side by side on the same video` | Nice-to-have; goes to whoever finishes their `v0.8.0` tasks first. |
| M3-B1 | B | `Feature: Python sidecar service for the hardest modes` | Waits on the decision about a Python service in the deploy. |
| M3-B2 | B | `Feature: Bugs mode with an open-vocabulary detector and a text prompt` | Needs M3-B1. |
| M3-B3 | B | `Feature: segmentation masks with SAM 2` | Needs M3-B1. |
| M3-B4 | B | `Feature: species naming for tracked birds and animals` | Stretch; pick after `v0.8.0`. |
| M3-B5 | B | `Feature: MegaDetector (MIT/Apache variant) for trail-cam footage` | Stretch; license variant to confirm first. |
| M3-B6 | B+F | `Feature: blur faces in the annotated video` | Stretch; likely Mason (backend) and Drew (toggle), decide at `v0.8.0`. |
| M3-F1 | F | `Feature: world AR labels with WebXR hit testing (Android Chrome)` | Stretch; needs an Android phone with ARCore to test. |
| D-A1 | new iOS repo | `Feature: Swift ARKit capture app that writes and uploads a bundle` | Needs a Mac with Xcode (open question). |
| D-A2 | iOS, B, F | `Feature: live depth streaming over WebSocket with 3D events in the Livestream log` | Needs D-A1. |
| D-A3 | iOS | `Feature: Speed and Detail capture profiles` | Needs D-A1. |
| I-1 to I-9 | | Idea backlog in `docs/planning/nextBacklog.md` | Ideas, not tasks yet; promote one into a task when both humans agree. |

## Section 6: Decisions to make in the moderator chat

From `docs/planning/nextBacklog.md`, "Open decisions": demo machine and GPU, keeping the core in Java, demo videos, the future of `VideoSummaryApp`, a Python sidecar, a Mac for the Swift app, Swift vs React Native, and whether LiDAR is its own release. Record each answer in `nextBacklog.md` and move any task it unblocks into an owner's section.

## Keeping the two files in sync

This file is identical in both repos. Any change to it (moving a task, adding one) is made in the same PR pair, one per repo.
