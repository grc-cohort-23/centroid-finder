# Centroid Finder: Livestream Session Report App

Idea doc from 2026-11-24, condensed for both agents. The original is a private Google Doc in Mason's Drive ("Centroid Finder: Livestream Session Report App"). Same file in both repos, on `next` only.

> **Status:** idea, not scheduled. Since this was written, the Multi-Mode plan made a **browser** version of Live mode the first step (Phase 2, no app store), and the LiDAR plan assumes the **native** side is Swift rather than React Native (open question for Mason). The event log and report below are still the target for Live mode.

## Summary

A phone app that runs live object detection with centroid markers, logs what it sees and where the phone went, and turns the log into a readable end-of-session report. Build the logging and the report before the fancy parts: the event log is what everything else depends on.

- **Live view:** camera feed with boxes, centroid dots, labels and tracking ids.
- **Event log:** timestamped objects, GPS, compass and motion sensor readings.
- **Report:** items, places, distance, speed, timeline, colors, plus an optional LLM narrative.
- **Optional:** tap an object for a vision-model description.

## User flow

1. Start session (permissions explained the first time).
2. Point the camera around; objects get a box, centroid dot and label like "cup #3"; a status bar shows time, distance and object count.
3. Optionally tap an object ("what is this?") or tap **Mark moment**.
4. End session: the report is built on the device in seconds; the narrative is fetched if online.
5. Share as PDF/HTML, export the raw log as JSON/CSV, or delete the session.

## Architecture

- **Phone:** camera pipeline sends every Nth frame (5 to 10 per second) to the detector; a small detector on-device; a SORT/ByteTrack-style tracker for stable ids; sensor logger (GPS 1 Hz, heading, accel/gyro, steps, barometer); an append-only local event store (SQLite or JSON Lines) plus thumbnail crops; an offline report generator.
- **Optional backend:** holds LLM and vision API keys (never in the app). `POST /narrative` (compact summary in, text out), `POST /describe` (one crop in, description out). Can also store sessions and serve a web report through the existing React frontend.
- **Data flow:** frames → detector → tracker → event log; sensors → same log; at the end the report generator reads the log and only a compact text summary goes to the backend.

## Event log

Every event has `t` in ms since session start.

| Event | Key fields | Rate |
|---|---|---|
| session | id, startTime, endTime, device, appVersion, model | once |
| detection | t, trackId, class, confidence, box, centroid, dominantColor | per processed frame, per object |
| track | trackId, class, firstSeen, lastSeen, maxConfidence, thumbnailPath, frames | once per track, updated |
| gps | t, lat, lon, accuracyMeters, altitude, speed | ~1/s |
| heading | t, degrees, accuracy | ~1/s |
| motion | t, accel, gyro, steps | summarized 1/s |
| moment | t, kind (user mark, new class, burst), note | as they happen |
| describe | t, trackId, prompt, response | on tap |

```json
{"type":"detection","t":83120,"trackId":7,"class":"dog","conf":0.88,"box":[412,220,160,140],"centroid":[492,290],"color":"#8a6b4f"}
```

Keep raw detections only in a short ring buffer and per-track summaries for the whole session, so an hour stays at a few MB.

## Report sections

Session overview; items seen (count per class, unique tracks, best thumbnail); locations (GPS path, stops over 2 minutes, place names); movement (distance, speeds, moving vs stationary, steps, elevation); timeline (marks, first sightings, busiest minute); dominant colors (k-means); narrative summary (LLM, from computed stats only); descriptions.

## Tech options

| Option | Strengths | Weaknesses |
|---|---|---|
| React Native (Expo) + vision-camera | same language as our frontend | native ML modules; dev build needed (original recommendation) |
| Flutter + ML Kit | fast UI, good plugins | Dart is new to us |
| Mobile web (PWA) + ONNX Runtime Web | no app store, runs from a link | slower, limited background GPS (now our first step, via Live mode) |
| Native ARKit / ARCore | world anchors | two codebases (Swift is now the LiDAR plan's choice) |

Models: ship only MIT/Apache models (RF-DETR, YuNet); the original doc named YOLOv8n/YOLO11n, which are AGPL and ruled out by the Multi-Mode plan.

## Milestones

MVP: live detector with boxes and centroids; tracker with stable ids; event logging (detections, GPS, steps); end-session report (duration, item counts, distance, map path); JSON/CSV export. Stretch: LLM narrative and tap-to-describe, stops and reverse geocoding, color palettes, a shareable web report, AR anchors, a custom detector.

## Limits, risks and privacy

- GPS drifts 10 to 50 m indoors or between tall buildings; steps are more reliable indoors.
- Unique-object counts are approximate (an object that leaves and returns gets a new id).
- Battery and heat: lower detector rate, smallest model.
- Never save full video by default; keep detection on the device; API keys only on the backend, with rate limiting.
- Privacy: plain-language permissions; everything on the device by default; sending anything is opt-in and shows what is sent; detect "person" only, no face recognition, blur faces in thumbnails; clear recording indicator; one-tap delete; strip GPS from shared reports unless kept.
