# Centroid Finder: AR Navigation and Backend Plan

Idea doc from 2026-11-24, condensed for both agents. The original is a private Google Doc in Mason's Drive ("Centroid Finder: AR Navigation and Backend Plan"). Same file in both repos, on `next` only.

> **Status:** idea, not scheduled. The Multi-Mode plan calls this "Level 4, assistive AR": native app territory and a separate project unless Mason decides otherwise. The face blur, body cam redaction and LLM feedback ideas at the end can land earlier as features of the main app.

## Summary

Extend the session report app into a walking guide: the phone shows (and speaks) where to go, warns about obstacles, and can describe the scene. Three phases, each a working demo. The Express server and Java processor stay; we add session, report, route and AI endpoints beside the existing routes, and every API key stays on the server.

## 1. AR navigation for visually impaired users (and anyone)

- **AR layer:** arrows and a path over the camera view; the same guidance as speech and vibration.
- **Routing:** Google Routes API or Mapbox Directions, turned into spoken cues.
- **Precise positioning:** ARCore Geospatial API (Google Maps Live View) for better position and heading than GPS.
- **Audio and haptics:** "in 20 meters, turn left"; a tone that speeds up near a turn; vibration patterns (one buzz keep going, two turn, long stop).
- **AI scene description** on demand through our backend.
- **Obstacle warnings** from an on-device detector plus depth (LiDAR or ARCore depth): "person ahead, 2 meters".

Geospatial works well outdoors in cities with Street View coverage, in daylight, phone held up; poorly at night, indoors, rurally or pointed at the ground.

**Safety limits (in the app and the write-up):** GPS error is street-width, so never say "cross now" from GPS alone; vision LLM calls take seconds, so obstacle warnings must run on the device; it does not replace a white cane, guide dog or O&M training; the detector misses curbs, holes, glass and branches, so never say "path clear"; test with blind and low vision users before calling it accessible; audio is the main channel.

Apps to learn from: Be My Eyes / Be My AI, Seeing AI, Google Maps Live View, Google Lookout, Soundscape (open source), Lazarillo, BlindSquare. Our angle: a class project showing the full pipeline (detect, track, locate, guide, report) on our own centroid code.

## 2. Backend plan

**Reused:** the processor (post-process session clips), the CSV format, `jobRunner` and `jobStore` (report jobs with the same status polling), the Express app, config and validation, the status endpoint pattern, and the frontend `fetchJson` client and JS centroid lib.

**New modules:** `server/routes/sessions.js` + `server/lib/sessionStore.js` (sessions and JSON Lines event logs, atomic writes like `jobStore`); `server/lib/reportBuilder.js` (counts, distance, stops, timeline; report JSON plus CSV); `server/routes/route.js` + `server/lib/routing.js` (Routes/Mapbox wrapper, spoken cue text); `server/lib/llm.js` (one place for LLM/vision calls: key from `.env`, timeouts, rate limit, image size cap); `server/routes/ai.js`.

| Method and path | Purpose |
|---|---|
| `POST /api/sessions` | start a session, returns sessionId |
| `POST /api/sessions/:id/events` | append a batch of events |
| `POST /api/sessions/:id/end` | end and start a report job (jobRunner), returns jobId |
| `GET /api/sessions/:id/report` | report JSON (`?format=csv` for export) |
| `POST /api/route` | origin, destination, mode=walk → steps with cue text and coordinates |
| `POST /api/ai/describe` | one cropped frame in, one description out |
| `POST /api/ai/narrative` | session stats in, paragraph out |
| `POST /api/ai/feedback` | tracking CSV or summary in, plain-language feedback out |

Key rule: the phone and the frontend never hold an API key (`GOOGLE_MAPS_KEY` or `MAPBOX_TOKEN`, `LLM_API_KEY` live in the server's `.env`). The ARCore Geospatial key is the one on-device exception, restricted to the app's package name. Note the naming clash: the Wave 6 `sid` cookie is also called a session; pick distinct names (for example "walk session" or `captureId`) before building this.

## 3. Phased class plan

| Phase | Goal | Done when |
|---|---|---|
| 1. Live detection and session report | on-device detector with ids; event log; sessions endpoints; report via reportBuilder and jobRunner | a walk produces a report screen and a CSV export |
| 2. Map route with spoken directions | destination, `/api/route`, text-to-speech per turn, vibration; Geospatial heading where available | walk a campus route by audio alone (with a sighted spotter) |
| 3. AI descriptions and obstacle warnings | `/api/ai/describe` by tap or voice; on-device obstacle warnings with depth | spoken "person ahead, 2 meters" in a hallway; descriptions under 3 s |

## 4. Related ideas

- **LLM feedback on tracking data:** send the CSV or computed stats to `/api/ai/feedback` and get notes like "the object stopped for 4 seconds at 0:12" or "try a higher threshold". Compute stats in code; the LLM only explains them.
- **Automatic face blurring:** detect faces per frame, track them so the blur holds when the detector blinks, blur with padding; also plates and screens. Detectors miss profiles, distant and dark faces, so add a review step and blur generously. (Faces mode with blur is in the Multi-Mode plan.)
- **Body cam review and redaction:** an accountability tool for releasing footage with bystanders protected, not surveillance. Auto-blur faces, plates and screens; event timeline; reviewer marks; redacted export plus a redaction log; a person signs off on every redaction; no facial recognition of the public.
- **iPhone 14 Pro vs iPhone 17:** the 14 Pro has LiDAR (depth for obstacle distance); a base iPhone 17 does not but is faster. Make depth optional: LiDAR when present, monocular depth or box size otherwise.

## Next steps (from the original doc)

1. `sessions.js` and `sessionStore.js` with tests, in the `jobStore` and route test style.
2. Pick Google Maps or Mapbox and get a free-tier key into `.env`.
3. Try Google Maps Live View on campus to see where Geospatial works.
