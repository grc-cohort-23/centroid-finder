# Next: task list and backlog for future releases

Written 2026-12-03 from the plans in this folder. This is the work queue for the `next` branch: everything after Wave 6. Same file in both repos; change both together. How branches, flags and releases work: [`../BRANCHING.md`](../BRANCHING.md).

**Owners are assigned in [`TASKS-next.md`](../../TASKS-next.md)** at the repo root (Mason, Drew, or the moderator list). The Owner columns below are left blank so the two files can't disagree; `TASKS-next.md` wins. Each task is one branch from `next`, one PR into `next`, with the PR title shown (category first). B = backend repo, F = frontend repo, B+F = a matching PR in each (backend merges first), M = manual, no code.

## Release map

| Release | Lands on `main` when | Contents |
|---|---|---|
| `v0.6.0` | Wave 6 is finished (on `main`, not from `next`) | Everything in `TASKS.md` Wave 6, including Supabase removal and session ids |
| `v0.7.0` | Multi-Mode Phase 1 is demoable | Foundation (N-*), Multi-Mode Phase 1 (M1-*). LiDAR Phase 0 moved to `v0.8.0` on 2026-12-07: it waits on the iPhone clips |
| `v0.8.0` | Phase 2 is demoable | Multi-Mode Phase 2 (M2-*) with Live mode, LiDAR Phases 0 to 2 (sample clips and bundle spec, depth upload, `depth3d`, 3D viewer) |
| `v0.9.0` | Stretch modes are demoable | Multi-Mode Phase 3 (M3-*), LiDAR Phase 3 (Swift app, live depth) if there is a Mac |
| `v1.0.0` | Final hand-in | Whatever is on `main` at the end, with the README and demo video |

A phase that isn't demoable by the end of the class simply doesn't release; its code stays on `next` behind its flag, and `main` stays the last good version.

## Feature flags

One row per flag; remove the flag in the release that makes the feature permanent.

| Flag | Hides | Added by | Remove when |
|---|---|---|---|
| `modes` | `GET /api/modes`, the `mode` param on `/process`, the mode gallery | M1-B3, M1-F1 | `v0.7.0` if Phase 1 ships |
| `live` | Live mode page and camera source switch | M2-F4 | `v0.8.0` |
| `depth3d` | `/api/captures`, the Captures page and 3D viewer | D-B5, D-F1 | `v0.8.0` |
| `webgpu` | in-browser detection (preview and full jobs) | M1-F4 | `v0.8.0` |

## Foundation (N), first on `next`

| ID | Repo | PR title | Depends on | Owner |
|---|---|---|---|---|
| N-0 | B+F | `Feature: feature flags read from FEATURES (server) and VITE_FEATURES (frontend)` | none | |
| N-1 | B | `Other: one Docker container that builds the JAR and the frontend and serves both from Express` (was the parked B-H1) | `v0.6.0` | |
| N-2 | B | `Documentation: hosting guide (local, Cloudflare quick tunnel, Hugging Face Space)` | N-1 | |
| N-3 | B+F | `Tests: Java and JS color pipelines produce the same CSV on ball.mp4 in CI` | none | |

## Multi-Mode Tracking (M), from [`multiModeTrackingPlan.md`](multiModeTrackingPlan.md)

### Phase 1: Foundation modes, no ML dependency (`v0.7.0`)

| ID | Repo | PR title | Depends on | Owner |
|---|---|---|---|---|
| M1-D1 | B+F | `Documentation: tracks CSV and summary JSON format agreed for all modes` | none | both |
| M1-B1 | B | `Refactoring: Detector and Tracker interfaces, with today's color pipeline as ColorDetector and SingleTargetTracker` | M1-D1 | |
| M1-B2 | B | `Feature: TrackingApp CLI with named flags, tracks CSV, summary JSON and exit code 7` | M1-B1 | |
| M1-B3 | B | `Feature: mode catalog (server/lib/modes.js) and GET /api/modes` | N-0 | |
| M1-B4 | B | `Feature: /process accepts mode and params; jobRunner builds args per mode; jobs store mode` | M1-B2, M1-B3 | |
| M1-B5 | B | `Feature: Motion mode (OpenCV MOG2) with an IoU tracker` | M1-B2 | |
| M1-B6 | B | `Feature: Click to track mode (OpenCV CSRT) from a box on the first frame` | M1-B2 | |
| M1-B7 | B | `Feature: Faces mode (YuNet via OpenCV FaceDetectorYN) and a model download script` | M1-B2 | |
| M1-F1 | F | `Feature: mode gallery built from GET /api/modes; Color keeps the picker and slider` | M1-B3 | |
| M1-F2 | F | `Feature: settings panels for Motion, Click to track (draw a box) and Faces` | M1-F1 | |
| M1-F3 | F | `Feature: results list tracks and counts per label; exports per track` | M1-B4 | |
| M1-F4 | F | `Feature: WebGPU preview of Faces on the thumbnail (onnxruntime-web, WASM fallback)` | M1-B7 | |

### Phase 2: Model modes, multi-object tracking and Live mode (`v0.8.0`)

| ID | Repo | PR title | Depends on | Owner |
|---|---|---|---|---|
| M2-B1 | B | `Feature: ONNX Runtime Java and RF-DETR Nano for the Objects mode with a class filter` | M1-B4 | |
| M2-B2 | B | `Feature: ByteTrack tracker (Kalman filter and two-pass IoU matching)` | M1-B2 | |
| M2-B3 | B | `Feature: Cars mode with counts and a crossing line` | M2-B1, M2-B2 | |
| M2-B4 | B | `Feature: Animals and birds mode (RF-DETR filtered classes)` | M2-B1, M2-B2 | |
| M2-B5 | B | `Feature: annotated MP4 with boxes and ids` | M2-B2 | |
| M2-B6 | B | `Feature: POST /preview/:filename?mode= detects on one frame` | M2-B1 | |
| M2-B7 | B | `Performance: pick CUDA or OpenCL when present, record the backend and progress in the job` | M2-B1 | |
| M2-F1 | F | `Feature: boxes drawn on the preview for model modes` | M2-B6 or M1-F4 | |
| M2-F2 | F | `Feature: results player with boxes and ids synced to the CSV` | M1-F3 | |
| M2-F3 | F | `Feature: full jobs in the browser with WebGPU, uploading the CSV and JSON as a finished job` | M1-F4 | |
| M2-F4 | F | `Feature: Live mode from the camera (overlay, record, counters, event log)` | M2-F3 | |
| M2-F5 | F | `Feature: compare two modes side by side on the same video` | M2-F2 | |

### Phase 3: Stretch modes (`v0.9.0`)

| ID | Repo | PR title | Depends on | Owner |
|---|---|---|---|---|
| M3-B1 | B | `Feature: Python sidecar service for the hardest modes` | M2-B2 | |
| M3-B2 | B | `Feature: Bugs mode with an open-vocabulary detector and a text prompt` | M3-B1 | |
| M3-B3 | B | `Feature: segmentation masks with SAM 2` | M3-B1 | |
| M3-B4 | B | `Feature: species naming for tracked birds and animals` | M2-B4 | |
| M3-B5 | B | `Feature: MegaDetector (MIT/Apache variant) for trail-cam footage` | M2-B1 | |
| M3-B6 | B+F | `Feature: blur faces in the annotated video` | M1-B7, M2-B5 | |
| M3-F1 | F | `Feature: world AR labels with WebXR hit testing (Android Chrome)` | M2-F4 | |

## LiDAR depth capture (D), from [`lidarDepthCapturePlan.md`](lidarDepthCapturePlan.md)

| ID | Phase | Repo | PR title | Depends on | Owner |
|---|---|---|---|---|---|
| D-M1 | 0 | M | Record 3 sample clips with Stray Scanner on the iPhone 14 Pro and measure true distances | none | |
| D-B1 | 0 | B | `Documentation: depth session bundle spec in docs/planning/depthBundle.md` | D-M1 | |
| D-B2 | 0 | B | `Feature: DepthBundleReader reads meta, frames.csv, intrinsics, depth and confidence PNGs` | D-B1 | |
| D-B3 | 0 | B | `Feature: DepthProjector turns a 2D centroid plus mask into a world-space 3D point` | D-B2 | |
| D-B4 | 0 | B | `Tests: 3D centroid matches tape-measured distance on the sample bundles` | D-B3 | |
| D-B5 | 1 | B | `Feature: POST /api/captures uploads and validates a bundle zip` | D-B1, `v0.6.0` session ids | |
| D-B6 | 1 | B | `Feature: depth3d mode in the processor writes tracks3d.csv and summary.json` | D-B3 | |
| D-B7 | 1 | B | `Feature: jobRunner and mode catalog run depth3d jobs for a capture` | D-B5, D-B6 | |
| D-B8 | 1 | B | `Feature: 3D tracker with Kalman smoothing and speed in m/s` | D-B6 | |
| D-B9 | 1 | B | `Feature: downsampled cloud.ply per keyframe and GET route to fetch it` | D-B6 | |
| D-H1 | 1 | B | `Documentation: phone demo hosting guide and chunked bundle upload` | D-B5, N-1 | |
| D-F1 | 2 | F | `Feature: Captures page with bundle upload and capture list` | D-B5 | |
| D-F2 | 2 | F | `Feature: point cloud viewer with React Three Fiber, 3D track and camera path` | D-B9 | |
| D-F3 | 2 | F | `Feature: video scrubber synced to the 3D viewer, distance and speed chart` | D-F2 | |
| D-A1 | 3 | new iOS repo | `Feature: Swift ARKit capture app that writes and uploads a bundle` | D-B1, a Mac | |
| D-A2 | 3 | iOS, B, F | `Feature: live depth streaming over WebSocket with 3D events in the Livestream log` | D-A1, D-B7 | |
| D-A3 | 3 | iOS | `Feature: Speed and Detail capture profiles` | D-A1 | |

## Idea backlog (unscheduled)

Pick from here only when both humans agree; give the idea tasks above first.

| ID | Idea | Source | Note |
|---|---|---|---|
| I-1 | LLM feedback on a tracking CSV ("stopped 4 s at 0:12", "try a higher threshold") | [AR Navigation](arNavigationPlan.md) | small; stats computed in code, LLM only explains; key on the server |
| I-2 | Session event log and end-of-session report for Live mode | [Livestream app](livestreamSessionReportApp.md) | natural follow-up to M2-F4 |
| I-3 | Server-side live source (RTSP/HTTP camera) pushed over SSE or WebSocket | [Multi-Mode](multiModeTrackingPlan.md#live-feed-and-ar) | fixed-camera monitor |
| I-4 | Pan-tilt servo tracker (Arduino, about $30) | [Hardware ideas](hardwareAndStretchIdeas.md) | uses Live mode's track |
| I-5 | Body cam review and redaction tool | [AR Navigation](arNavigationPlan.md) | builds on M3-B6 face blur |
| I-6 | Heatmap, speed and physics lab mode (gravity from a thrown ball, pendulum period) | [Hardware ideas](hardwareAndStretchIdeas.md) | uses existing CSVs |
| I-7 | Location dashboard for a batch of videos | [Hardware ideas](hardwareAndStretchIdeas.md) | extends the Wave 6 metadata page |
| I-8 | AR walking guide for visually impaired users | [AR Navigation](arNavigationPlan.md) | separate project; needs real users to test |
| I-9 | Moonshots: visual microphone, multi-camera 3D, heart rate from video, motion amplification | [Hardware ideas](hardwareAndStretchIdeas.md) | demo wow factor only |

## Open decisions (Mason and Drew)

1. Which machine runs jobs for demos, and which GPU does it have? (decides M2-B7)
2. Does the professor want the core to stay in Java? (hybrid stays the plan if yes)
3. Demo videos: one each for faces, cars, an animal or bird, ideally bugs.
4. Keep `VideoSummaryApp` forever, or move Color onto `TrackingApp` once the frontend uses modes?
5. Python sidecar in the deploy, or Phase 3 local-only?
6. Is there a Mac for the Swift capture app (D-A*), or Stray Scanner for the whole class?
7. Does the Swift capture plan replace the React Native plan in the Livestream doc?
8. LiDAR as part of `v0.7.0`/`v0.8.0` (as above) or its own release?
9. Owners per phase (the Multi-Mode plan suggested Drew on processor work and Mason on server and frontend, which is the reverse of today's lanes in `CLAUDE.md`).
