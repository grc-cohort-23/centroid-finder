# Centroid Finder: LiDAR Depth Capture Plan

Written 2026-12-02 for Mason (`sabinMas`) and Drew (`onjamm`). The living version, with comments, is the Claude Doc "Centroid Finder: LiDAR Depth Capture Plan": https://claude.ai/artifact/J6mE6A2tXD8duZqRGGwA7K. This file is a copy for both agents, on the `next` branch only. Same file in both repos; change both together.

> **Status:** future work, nothing assigned. Phases 0 to 2 can start after `v0.6.0` (Wave 6) is tagged. Mason, 2026-12-02: no thermal camera or rig; push the iPhone 14 Pro to its limits. The tasks are D-* in [`nextBacklog.md`](nextBacklog.md).

## Short answer

Yes. An iPhone 14 Pro has a rear LiDAR scanner, and ARKit hands us a depth map, a confidence map, the color frame, camera intrinsics and the phone's 6-DoF pose in one object per frame, all on the same clock. That is a time-synced 3D sensor out of the box.

What we get per frame (approximate, from ARKit `ARFrame.sceneDepth`):

| Stream | Size | Rate | Notes |
|---|---|---|---|
| Color image | 1920 x 1440 | up to 60 fps | YUV, same timestamp as depth |
| Depth map | 256 x 192 | up to 60 fps | Float32 meters, upsampled from the LiDAR dots by Apple |
| Confidence map | 256 x 192 | up to 60 fps | low / medium / high per pixel |
| Camera pose | 4 x 4 matrix | every frame | world tracking, meters, drifts slowly |
| Intrinsics | 3 x 3 matrix | every frame | fx, fy, cx, cy for the color image |

Limits we must design around:

- **Range about 5 m.** Good for a room, a hallway, a desk or a pet; not a soccer field.
- **Low resolution.** We take depth from the 2D detection mask, not the other way round.
- **Dark, shiny and glass surfaces** give holes or bad values. Drop low-confidence pixels.
- **iOS Pro models only** (iPhone 12 Pro and later Pro, iPad Pro). A base iPhone 17 has no LiDAR; an iPhone 17 Pro does.
- **No browser access.** Safari and WebXR cannot read LiDAR depth, so capture needs a native app, in Swift.
- **A Swift app needs a Mac with Xcode.** A free Apple ID can install it on your own phone (re-sign every 7 days). Until then we capture with the free Stray Scanner app.
- **Heat and storage.** Raw depth at 60 fps is about 6 MB/s; record depth at 15 to 30 fps unless we need more.

## Pushing the iPhone 14 Pro to its limits

Not everything at full rate at once: 4K color, scene mesh and on-device detection together heat the phone and throttle it within minutes. Phase 0 measures what each profile really sustains.

| Capability | What it adds | Limit to expect | Phase |
|---|---|---|---|
| Raw `sceneDepth` + confidence | per-pixel depth every frame | 256 x 192, about 5 m | 0 |
| `smoothedSceneDepth` | less flicker on still scenes | lags on fast motion | 1 |
| 1920 x 1440 at 60 fps | fastest depth and pose rate | depth stays 256 x 192 | 0 |
| 4K color in ARKit (iOS 16+) | sharper color, nicer point cloud | about 30 fps, more heat | 3 |
| `captureHighResolutionFrame` | full-resolution keyframe with pose | a few per second at most | 3 |
| Scene mesh with classification | live labeled 3D mesh of the room | coarse, extra heat | 3 |
| Person segmentation with depth | a person mask every frame | people only | 3 |
| Vision / Core ML on the Neural Engine | on-phone detection fused with depth | run on a smaller frame at 15 to 30 fps | 3 |
| Core Motion | accel and gyro ~100 Hz, barometer, compass | ARKit already fuses the IMU into pose | 1 |

Two capture profiles:

- **Speed:** 1920 x 1440 at 60 fps, raw depth and confidence every frame, on-device detection, IMU log. For fast-moving things.
- **Detail:** 4K color at 30 fps, smoothed depth, scene mesh every second, a high-resolution keyframe every few seconds. For room scans that look great in the 3D viewer.

Skipped on purpose: ProRes (ARKit can't record it; files are huge). The AVFoundation LiDAR depth camera gets one Phase 0 test (maybe denser depth, but no pose, so tripod only). All figures are approximate; Phase 0 checks them on the actual phone.

## What a capture records: the depth session bundle

One capture is a zip. Every stream is keyed by the same frame index and ARKit timestamp. The layout copies the open source Stray Scanner app's export, so we can start with that app and switch to our own later without touching the backend.

| File | Contents | Why |
|---|---|---|
| `meta.json` | device, iOS version, app version, depth fps, color size, depth size, units, sessionId | lets the backend reject a bundle it can't read |
| `rgb.mp4` | H.264 or HEVC color video, 1920 x 1440 or 1280 x 960 | small; the processor already reads video |
| `depth/000000.png` … | 16-bit grayscale PNG, millimeters, 256 x 192 | lossless; Java ImageIO reads it |
| `confidence/000000.png` … | 8-bit PNG, 0 low, 1 medium, 2 high | drop bad depth pixels |
| `frames.csv` | frame, timestamp_s, tx, ty, tz, qx, qy, qz, qw | camera pose in world meters |
| `camera_matrix.csv` | 3 x 3 intrinsics for the color image | back-projects pixels into 3D |
| `imu.csv` (optional) | timestamp, accelerometer, gyro | motion and smoothing |

Rules that keep it time-synced:

- `timestamp_s` is ARKit's frame timestamp; color, depth, confidence and pose for one frame share it exactly.
- Depth may be saved at a lower rate than video; the backend pairs frames by **index**, never by nearest wall-clock time.
- Intrinsics are for the full color image; scale them to the depth size (1920 to 256 is a factor of 7.5) before back-projecting.
- About 90 MB per minute at 30 fps depth plus 1080p video. Bundle upload gets its own, larger size limit than `MAX_UPLOAD_MB` (200 MB).

## Architecture

One capture app and one new processing mode, `depth3d`; everything else is reused (upload route, `jobRunner`, `jobStore`, the Java processor, `results/`). The 2D modes from the Multi-Mode Tracking plan find the object in the color frame; depth turns each 2D centroid into a 3D point in meters.

1. **Capture app (iPhone, Swift + ARKit).** `ARWorldTrackingConfiguration` with `frameSemantics = .sceneDepth`. Each `ARFrame` goes into the bundle (color via `AVAssetWriter`, depth and confidence as PNGs, pose as a CSV row). Phase 0 uses Stray Scanner instead.
2. **Upload.** Record first, upload after: `POST /api/captures` with the zip (Phase 1). Live streaming (Phase 3) sends frames over a WebSocket at 10 to 15 fps, and the server writes them into the same bundle layout.
3. **Backend ingest (Node).** `routes/captures.js` checks the zip (size, `meta.json` version, matching frame counts, no paths outside the folder), unpacks to `captures/<captureId>/`, saves a capture record with the anonymous `sessionId`, and starts a `mode: "depth3d"` job through `jobRunner`.
4. **Java processor, `depth3d` mode.** Per sampled frame: run the chosen 2D mode on the color frame to get a mask and a 2D centroid; map the mask to the depth map (divide by 7.5), keep high-confidence depth, take the **median** depth inside the mask; back-project with scaled intrinsics (`x = (u - cx) * z / fx`, `y = (v - cy) * z / fy`); multiply by the frame's pose for world coordinates; track in 3D (ByteTrack-style matching, constant-velocity Kalman filter, speed in m/s). Outputs: `tracks3d.csv` (frame, timestamp, track_id, label, u, v, x, y, z, depth_m, confidence, speed_mps), the usual 2D CSV, `summary.json`, and a downsampled `cloud.ply` per keyframe. No new Java libraries (ImageIO reads 16-bit PNG, `java.util.zip` reads the bundle).
5. **Frontend (React).** A Captures page; a 3D viewer with three.js and React Three Fiber (MIT): point cloud, the track as a 3D line, the camera path, and a scrubber synced to the color video; a depth/speed chart.
6. **Livestream mode, upgraded.** Livestream events carry a 3D position and distance from the phone ("person entered at 2.4 m, left at 0.8 m").

## Phases

Each phase ends in a demo. Phases 0 to 2 need no Mac and no Swift.

| Phase | Length | What | Gate |
|---|---|---|---|
| 0. Prove it | ~1 week | Stray Scanner on the iPhone 14 Pro; three sample clips (ball rolling toward the camera, person in a hallway, desk scene) committed as sample bundles; bundle spec; a Java CLI prints the 3D centroid of a colored ball per frame | measured distance within ~5 cm of a tape measure at 1 to 3 m |
| 1. Backend depth mode | ~2 weeks | upload endpoint, `depth3d` mode with Color, `tracks3d.csv`, `summary.json`, `cloud.ply`, captureId on jobs, tests on the sample bundles | upload a bundle in the browser, download a correct `tracks3d.csv` |
| 2. 3D viewer | ~2 weeks | capture list, point cloud viewer with track and camera path, scrubber synced to video, distance and speed chart | a classmate opens a capture and sees the ball's path in 3D without help |
| 3. Own capture app and live mode | ~3 weeks, needs a Mac | Swift app writes and uploads the same bundle, then streams live over WebSocket; Livestream log gets 3D positions; other 2D modes plug into `depth3d` | live distance on the laptop within 0.5 s of the phone |

Stretch after Phase 3: ARKit scene mesh export, multi-object 3D tracking with RF-DETR, the AR walking guide using the same depth stream, depth-based face or body redaction.

## Hosting for a phone demo

Recommendation: demo for free from a laptop through a **Cloudflare quick tunnel**. For a link that works with the laptop off, pay $9 for one month of **Hugging Face PRO** and run the same Docker container as a Space. Both give the HTTPS link a phone needs.

| Option | Cost | Fits our container? | Catch |
|---|---|---|---|
| Cloudflare quick tunnel from Mason's PC | free | yes | PC must stay on; URL changes each start; testing only |
| Oracle Cloud Always Free Arm VM | free (card to sign up) | yes, 2 OCPU / 12 GB | halved in June 2026; Arm images; idle VMs reclaimed; we set up HTTPS |
| Render free | free | no, 512 MB RAM | sleeps after 15 min; disk wiped |
| Hugging Face Spaces (Docker) | PRO, $9/month | yes, 2 vCPU / 16 GB | sleeps when idle; disk not persistent |
| Fly.io shared CPU, 2 GB | ~$12.70/month | yes | figure from a blog; billed per second |
| Render paid 1 CPU, 2 GB | $25/month | yes | most expensive workable option |
| Hetzner CX23 | €5.99/month | yes | EU only; listed unavailable |

Hugging Face's free CPU tier no longer runs Docker for personal accounts. Upload bundles in chunks of about 50 MB, keep demo captures short. Prices checked 2026-12-02.

## Tasks

The 17 D-* tasks (phase, repo, PR title, dependencies) are in [`nextBacklog.md`](nextBacklog.md#lidar-depth-capture-d). New dependencies to approve before work starts: `three`, `@react-three/fiber`, `@react-three/drei` in the frontend (all MIT); `ws` (MIT) in the backend in Phase 3.

## Risks and open questions

| Risk | Effect | Fallback |
|---|---|---|
| No Mac for Swift builds | Phase 3 can't start | keep using Stray Scanner; school Mac lab; cloud Mac build service |
| Pose drift on long recordings | 3D path slowly bends | clips under 2 minutes; ARKit relocalizes in known areas |
| Object past 5 m or on glass | no depth for that frame | mark the frame `depth_missing`, keep the 2D centroid, never invent a z |
| Bundle too big to upload | upload fails or is slow | depth at 15 fps, 720p video, separate size limit |
| Only one phone has LiDAR | Drew can't capture | sample bundles in the repo let both develop and test |

Licenses: everything proposed is MIT, Apache 2.0 or Apple's SDK. Stray Scanner is only a capture tool; we copy its file layout, not its code.

Open questions for Mason:

1. Is there a Mac for the Swift app, or do we plan around Stray Scanner for the whole class?
2. Does this replace the React Native plan in the Livestream doc, or sit next to it? This plan assumes the capture side becomes Swift.
3. Is this its own release after Multi-Mode Phase 1, or folded into it? Phase 0 can start as soon as Wave 6 is tagged.
