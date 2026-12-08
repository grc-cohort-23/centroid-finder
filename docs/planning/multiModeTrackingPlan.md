# Centroid Finder: Multi-Mode Tracking Plan

Written 2026-12-01 for Mason (`sabinMas`) and Drew (`onjamm`). The living version, with comments, is the Claude Doc "Centroid Finder: Multi-Mode Tracking Proposal": https://claude.ai/artifact/BMcrCriiF87Ct2MXdWQ4hz

> **Status and timing**
>
> - **Now (during Wave 6):** remove Supabase and switch to anonymous session ids plus the local JSON job store. See [Hosting and data without Supabase](#hosting-and-data-without-supabase).
> - **After Wave 6 is merged:** everything else in this file (tracking modes, GPU, live feed and AR). Nothing below that section is assigned yet; it becomes the Wave 7 task list and backlog.
>
> The same file lives in both repos (`onjamm/centroid-finder` and `sabinMas/centroid-finder-frontend`) at `docs/planning/multiModeTrackingPlan.md`. Change both together.

## Summary

Centroid Finder should become "upload a video, pick what to track": a library of eight tracking modes (Color, Motion, Click to track, Faces, Objects, Cars, Animals and birds, Bugs) that all produce the same output, a list of tracks with an id, a label and a box per frame. We recommend keeping the Java processor at the center, running permissive-license models (RF-DETR, YuNet, MegaDetector V6) through OpenCV and ONNX Runtime Java, writing a ByteTrack tracker ourselves, and adding a Python sidecar only for the hardest modes. It ships in three phases, each one a working demo, and every current API and CSV contract keeps working.

## Where the project is today

The pipeline is solid and already shaped like a job system, so new tracking modes can plug into it rather than replace it. What is missing is any notion of *what* is being tracked beyond one target color.

- **Processor (Java 21, JavaCV 1.5.14).** `VideoSummaryApp` samples one frame every 0.5 s, binarizes it by Euclidean color distance, finds connected groups with DFS, and writes the centroid of the largest group. Output is `timestamp,x,y` per sampled frame, `-1,-1` when nothing matches. Exit codes 0 to 6 are a contract with the server.
- **Server (Express).** `routes/process.js` validates `targetColor` and `threshold`, reserves a concurrency slot, saves a job, and `lib/jobRunner.js` spawns `java -jar videoprocessor.jar <video> <csv> <color> <threshold>`. Jobs live in `jobStore` (JSON files) or `supabaseJobStore`. Upload, thumbnail, metadata and auth routes already exist.
- **Frontend (React 19, MUI, Vite).** Video list and upload, a live binarized preview of one frame (`useBinarizedPreview` runs the same color math in the browser), color picker and threshold slider, job polling, a jobs table, and CSV/JSON/TSV/PNG trajectory export.

Three things limit it as a computer vision project: it tracks one blob, it has no idea what the blob is, and it cannot tell two objects apart from frame to frame. Every proposal below targets those three gaps.

## The tracking mode library

Eight modes cover everything on our list, and five of them run on just two models: one general object detector and one face detector. Each mode is a detector plus a tracker, so every mode produces the same kind of output: tracks with an id, a label and a box per frame.

| Mode | What the user gets | Detector | Tracker | Difficulty |
| --- | --- | --- | --- | --- |
| Color (today) | Largest blob near a picked color | Existing Java color pipeline | Single target, or blob-to-track matching | Done |
| Motion | Anything that moves against a still background | OpenCV background subtraction (MOG2/KNN), already in JavaCV | IoU or ByteTrack | Easy |
| Click to track | User draws a box on frame 1, app follows that one thing | OpenCV CSRT/KCF tracker (classic) or SAM 2 (later) | Built into the tracker | Easy (CSRT) |
| Faces | Every face, with an id, plus optional blur for privacy | YuNet (OpenCV `FaceDetectorYN`, MIT) | ByteTrack | Easy |
| Objects | Any of the 80 COCO classes the user ticks (person, ball, cup, phone...) | RF-DETR Nano or Small (Apache 2.0) | ByteTrack | Medium |
| Cars | Car, truck, bus, motorcycle, bicycle, with counts and a crossing line | Same RF-DETR model, filtered classes | ByteTrack | Medium (reuses Objects) |
| Animals and birds | Bird, cat, dog, horse, cow, bear and other COCO animals; trail-cam footage via MegaDetector | RF-DETR filtered, or MegaDetector V6 Apache/MIT variant | ByteTrack | Medium |
| Bugs | Insects and other things COCO does not know | Open-vocabulary detector (OWLv2 or Grounding DINO, text prompt "bee") or a fine-tuned RF-DETR | ByteTrack | Hard |

Two stretch add-ons sit on top of any mode rather than being modes: **species naming** (crop each tracked bird or animal and run a classifier on it) and **segmentation masks** (RF-DETR-Seg or SAM 2 instead of boxes, for exact outlines and area).

Bugs are the hard one on purpose. COCO, the dataset nearly every off-the-shelf detector is trained on, has no insect class, so bugs need either a text-prompted open-vocabulary model or a small custom training run. That makes Bugs a good showcase feature for the later phases rather than the first one.

## Libraries and tools researched

The shortlist favors permissive licenses (MIT, Apache 2.0) because the backend repo is public under MIT, and the most famous option, Ultralytics YOLO, is AGPL-3.0. Ultralytics says AGPL use requires publishing the full source of the whole application, and that APIs or cloud services using YOLO behind the scenes need a paid Enterprise License ([Ultralytics license](https://www.ultralytics.com/license)).

| Tool | Role | License | Why it is on the list |
| --- | --- | --- | --- |
| [RF-DETR](https://github.com/roboflow/rf-detr) (Roboflow) | General object detector, 80 COCO classes; Seg variant gives masks | Apache 2.0 for Nano, Small, Medium, Large and all Seg sizes; some other sizes use Roboflow's own model license | Modern, accurate, permissive. Nano: 48.4 COCO AP at 2.3 ms on a T4 GPU (Roboflow's numbers) |
| [Ultralytics YOLO26/YOLO11](https://www.ultralytics.com/license) | General detector, the best known and best documented | AGPL-3.0, or paid Enterprise | Easiest to learn from, but the license would pull the app into AGPL. Fine for experiments, not recommended to ship |
| [YuNet](https://huggingface.co/opencv/face_detection_yunet) (OpenCV Zoo) | Face detector with 5 landmarks | MIT | Tiny ONNX model, runs through OpenCV's `FaceDetectorYN`, which JavaCV already ships. Finds faces from about 10 to 300 px |
| MediaPipe Face Detector | Face detector, alternative to YuNet | Apache 2.0 | Strong on phones and the web; less convenient from Java |
| [MegaDetector V6](https://microsoft.github.io/MegaDetector/model_zoo/) (Microsoft) | Animal, person, vehicle detector for camera-trap footage | Mixed: MIT (YOLOv9 variants), Apache 2.0 (RT-DETR variants), AGPL (YOLOv10 and others) | Built for wildlife. Pick an MIT or Apache variant, for example MDV6-apa-rtdetr-c |
| [Pytorch-Wildlife classifiers](https://microsoft.github.io/Pytorch-Wildlife/model_zoo/) | Species classifiers (Serengeti about 48 species, Deepfaune about 44 European species, Amazon about 36) | Not stated on the model zoo page | Good for a species-naming add-on; check each license before shipping |
| OWLv2 / Grounding DINO | Open-vocabulary detectors: find anything named in a text prompt | Apache 2.0 (both, per their repos; to confirm) | The realistic path to Bugs and to "type what you want to track". Heavy, Python-first, slow on CPU |
| [Roboflow trackers](https://trackers.roboflow.com/latest/) | SORT, ByteTrack, OC-SORT, BoT-SORT and more, one API | Apache 2.0 (v2.7.0) | Drop-in multi-object tracking if we use Python |
| ByteTrack (original) | Multi-object tracker | MIT | Small enough (Kalman filter plus IoU matching) to write in Java ourselves |
| DeepSORT | Tracker with appearance re-identification | GPL-3.0 in common implementations | Skip: license, and BoT-SORT does the same job |
| OpenCV (via JavaCV, already a dependency) | Background subtraction, CSRT/KCF trackers, DNN module, drawing boxes on frames | Apache 2.0 | Already in the pom. Motion, Click to track and Faces need no new dependency |
| ONNX Runtime Java | Runs exported ONNX models from Java, CPU or GPU | MIT | The standard way to run RF-DETR or MegaDetector inside the Java processor |
| Deep Java Library (DJL) | Higher-level Java ML library over ONNX Runtime and PyTorch | Apache 2.0 | Friendlier API than raw ONNX Runtime, more to learn |
| SAM 2 (Meta) | Segment and follow anything from one click | Apache 2.0 | The premium version of Click to track; needs a GPU to be pleasant |

Two tools were looked at and left out of the core: Roboflow Universe has several community insect datasets that could train a Bugs model, but each dataset carries its own license; and BirdNET identifies birds by sound, which is a different project.

## Architecture options

**Recommendation: stay in Java for the core modes and add a small Python sidecar only when we reach the modes Java cannot run well.** The Java processor is the graded heart of the project, JavaCV already bundles OpenCV's DNN module, and ONNX Runtime Java can run any model we export once from Python.

| | A. All Java (ONNX Runtime or DJL) | B. Python sidecar for everything | C. Hybrid (recommended) |
| --- | --- | --- | --- |
| How it works | Export models to ONNX once; Java loads them and runs every frame | New FastAPI service runs Ultralytics/RF-DETR/trackers; Node calls it instead of the JAR | Java runs Color, Motion, Click to track, Faces, Objects, Cars, Animals. Python runs Bugs (open vocabulary) and SAM 2 |
| Keeps the Java processor central | Yes | No, Java becomes legacy | Yes |
| New dependencies | ONNX Runtime Java (about one pom entry) | Python, PyTorch, a second service to deploy | Both, but Python only in phase 3 |
| What we write ourselves | Pre and post-processing (resize, normalize, decode boxes, NMS) and ByteTrack in Java | Very little, libraries do it all | Java parts as in A; sidecar is a thin wrapper |
| Learning value for a CV class | High: you see how detection and tracking really work | Low: mostly glue | High |
| Risk | Some models do not export cleanly to ONNX (open-vocabulary ones especially) | Two runtimes, Docker, GPU questions | Moderate, and it is phased |

![Proposed architecture: React frontend, Express server, Java processor (frames, detector, tracker, writers), optional Python sidecar for the hard modes, results folder](img/multiModeTracking-architecture.png)

The frontend and server barely change shape: the server learns a `mode` and passes it on, and the processor grows a detector and a tracker stage between frames and the CSV.

## How it fits the existing pipeline

Every current contract stays working: a request with no `mode` is a color job, runs the same JAR arguments and writes the same `timestamp,x,y` CSV. New modes are additive.

**Processor (Java).** Add two small interfaces and one new entry point, and wrap today's pipeline as the first implementation.

- `Detector`: takes a frame, returns a list of `Detection` (label, confidence, box, centroid). Implementations: `ColorDetector` (wraps `BinarizingImageGroupFinder`, returning every group instead of only the largest), `MotionDetector`, `YuNetFaceDetector`, `OnnxObjectDetector` (RF-DETR or MegaDetector, with a class filter).
- `Tracker`: takes the detections for one frame and returns `Track`s with stable ids. Implementations: `SingleTargetTracker` (today's behavior), `IouTracker` (simplest), `ByteTracker` (Kalman filter plus two-pass IoU matching).
- `TrackingApp` with named flags (`--mode faces --input a.mp4 --output out --fps 10 --classes car,bus --confidence 0.4`). `VideoSummaryApp` keeps its positional arguments so the server and tests do not break. Exit codes 0 to 6 stay; add 7 for "model file missing or failed to load".
- Sampling changes meaning. Today one frame every 0.5 s is enough for one blob, but trackers match boxes between neighboring frames, so detection modes should default to about 10 frames per second, with the rate as a setting.

**Server (Node).** `routes/process.js` accepts `mode` plus per-mode params and validates them against a mode catalog (`server/lib/modes.js`), which `GET /api/modes` also serves to the frontend. `jobRunner.runJob` builds the argument list from the mode instead of hard-coding color and threshold, and for sidecar modes calls the Python service over HTTP instead of spawning Java. `jobStore` saves `mode` and `params` on each job record (`mode` defaults to `"color"`). The concurrency cap matters more now, since model jobs are slower: consider a cap per mode.

**Output.** Detection modes write a long-format CSV, one row per track per sampled frame, plus a small JSON summary:

```csv
timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h
0.00,0,1,car,0.91,412,288,360,250,104,76
0.00,0,2,person,0.84,120,300,98,240,44,120
0.10,1,1,car,0.90,418,289,366,251,104,76
```

`x,y` is still the centroid, so the existing trajectory export and PNG keep working per track. The JSON lists each track (id, label, first and last seen, frame count, average confidence) and per-label counts, which feeds the results screen and answers questions like "how many cars passed". An optional annotated MP4 with boxes and ids drawn on (OpenCV can draw and JavaCV can encode) is the single most impressive thing to show in a demo.

## Frontend experience

The flow becomes three steps on one page: pick a video, pick what to track, check the preview and run. The color picker and threshold slider do not go away; they become the settings panel of the Color mode.

1. **Pick a video.** Unchanged: the list and the existing upload.
2. **Pick a mode from a gallery.** A grid of cards built from `GET /api/modes`: icon, name, one line on what it finds, a speed badge (Fast, Medium, Slow) and a "needs GPU" or "experimental" tag where true. The server owns the catalog, so adding a mode does not need a frontend release.
3. **Tune the mode.** Each card opens its own settings: Color keeps the picker and slider; Objects, Cars and Animals show class chips (tick car, bus, truck) and a confidence slider; Faces offers "blur faces in the output video"; Click to track asks the user to drag a box on the thumbnail; Bugs takes a text prompt ("bee", "ant"). Shared settings: frames per second and "also make an annotated video".
4. **Preview before running.** Today's live binarized preview stays for Color. For model modes, the detector runs on the thumbnail frame only (in the browser with WebGPU where possible, see GPU options, otherwise through a new `POST /preview/:filename?mode=...`) and `ThumbnailCanvas` draws the boxes on top. One frame is cheap, and it shows the user whether the mode sees their subject before they wait for a full job.
5. **Results.** The job page plays the video with boxes and track ids drawn on a canvas synced to the CSV timestamps (or plays the annotated MP4 when one was made), lists tracks with label and time on screen, shows counts per label, and keeps the existing CSV, JSON, TSV and trajectory PNG exports, now per track.

A nice touch for the demo: let a user run a second mode on the same video and compare the two results side by side, for example Color versus Objects on the salamander clip.

## Licensing, performance and risks

**Licensing.** Both repos are public and the backend is MIT. Rule of thumb: ship only MIT or Apache 2.0 code and weights, and note each model's license in the mode catalog so it shows in the app. That rules out Ultralytics YOLO, the AGPL MegaDetector variants and GPL DeepSORT for anything we ship. Training data matters too: some benchmark and community datasets are non-commercial (MOT17 is CC BY-NC-SA 3.0), which is fine for a class project but should be written down.

**Performance.** The published speed numbers are on GPUs (RF-DETR Nano 2.3 ms on a T4 with TensorRT), and our server will most likely run on a laptop CPU. Expect model modes to be many times slower than the color pipeline; we should measure on our own machines before promising anything. Levers, in order of impact: sample fewer frames per second, shrink the input size, use the smallest model (Nano, or YuNet for faces), use an int8 quantized model where one exists, and only then a GPU. Model files are tens to hundreds of MB, so they should be downloaded by a setup script, not committed to git.

**Risks.**

- ONNX export and post-processing are the fiddliest part of the Java route (decoding boxes, non-max suppression). Mitigation: start with YuNet, whose decoding OpenCV already does, then do RF-DETR.
- Long jobs on a single server. Mitigation: per-mode concurrency caps, progress reporting (frames done out of total) in the job status, and a max video length.
- Privacy. Face and person tracking on uploaded videos is sensitive. Offer face blur, keep videos private to the session that uploaded them, and never add face recognition (identifying who someone is). Detection and anonymous ids only.
- Course rules. The backend README still says AI may not write class implementations; we agreed that rule is outdated, but the professor should see the new direction before the big Java pieces are written.
- Scope. Eight modes is a lot. The roadmap below makes each phase demoable on its own, so stopping early still leaves a finished product.

## Hosting and data without Supabase

> **This section happens now, during Wave 6.** Everything else in this file waits until Wave 6 is merged.

**Decision (Mason, 2026-12-01): cut Supabase, identify visitors with an anonymous session id, keep storage local, and ship the whole app as one Docker container.** Supabase is already optional in the code: with no `SUPABASE_*` variables the server uses the file-based `jobStore` and the frontend runs guest-only, so removing it is mostly deletion. This replaces decisions D8 and D9 and the S-0 setup in `TASKS.md`.

**Session ids instead of accounts.**

- On a visitor's first request the server sets a cookie `sid` holding a random UUID (httpOnly, SameSite=Lax, 30-day expiry). No sign-up, no passwords, no emails stored.
- A small middleware replaces `lib/auth.js`: it reads or creates `sid` and sets `req.sessionId`. Every job is saved with that `sessionId`, and `/api/jobs`, status, results and uploads only return rows for the same session.
- Uploads go to `videos/<sessionId>/` so visitors never see each other's videos. A cleanup task deletes sessions, videos and results older than a set age (for example 7 days).
- Trade-off: clearing cookies or switching browsers loses your history. For a class demo that is fine, and it is the private-by-default choice for face and person videos.

**Storage stays local.** Keep the existing JSON-file `jobStore` and add a `sessionId` field; it already handles stuck jobs on restart. If we later want filtering or stats across many jobs, swap it for SQLite (one file, no server) behind the same `saveJob/getJob/updateJob/listJobs` interface. Videos, CSVs, JSON and annotated MP4s are plain files in `videos/` and `results/`.

**Hosting: one container, not two services.** Express serves the built frontend (`vite build` output) as static files next to the API, so there is one URL, no CORS setup, and the session cookie just works. A single Dockerfile installs Java 21, Node and ffmpeg, builds the JAR and the frontend, and starts `node index.js`.

| Where | Cost | Good for | Catch |
| --- | --- | --- | --- |
| Our own laptop (`docker run` or `npm` as today) | Free | Development and the in-class demo | Only reachable on our machine or network |
| Laptop plus a free tunnel (Cloudflare Tunnel or similar) | Free | Showing the professor a public link while everything stays local | Laptop must be on during the demo |
| Hugging Face Spaces, Docker | Free CPU tier | An always-available public link | Sleeps when idle; disk is wiped on restart, which suits throwaway sessions |

Vercel is no longer needed: splitting the frontend onto Vercel would make the session cookie cross-site, which browsers increasingly block. If we ever want Vercel back for the frontend, the session id can travel in a header from `localStorage` instead of a cookie.

## GPU options: the host's GPU and the visitor's WebGPU

**Decision (Mason, 2026-12-01): run models in the visitor's browser with WebGPU when it is available, and fall back to the server, which uses its own GPU if it has one and the CPU otherwise.** Both paths load the same ONNX model files and write the same CSV, so the rest of the app does not care where a job ran. A software "mock GPU" would not help: it still runs on the CPU.

**1. The visitor's GPU (WebGPU in the browser).**

- ONNX Runtime Web (`onnxruntime-web`) has a WebGPU backend and a WebAssembly CPU fallback. It runs the same exported ONNX models as the Java side.
- The browser plays the video in a hidden `<video>`, grabs frames to a canvas at the chosen frames per second, runs the detector, and runs a JavaScript tracker (IoU, then ByteTrack). Results stream into the page live, so the user watches boxes appear as it works.
- When it finishes, the page uploads only the CSV and JSON to the server as a finished job. The video never has to leave the visitor's computer, which is a real privacy point for face videos, and the server does no heavy work.
- Best fits: the live preview first (detect on the current frame as settings change, like today's color preview), then full jobs for small models. YuNet is tiny; RF-DETR Nano is tens of MB to download once, then cached by the browser.
- Limits: WebGPU is in current Chrome and Edge and arriving in other browsers; older browsers or phones fall back to WASM (slow) or to the server. Long videos in a browser tab are fragile (tab closed, laptop sleeps), so long jobs should still go to the server.

**2. The host's GPU (server side, the machine we run on).**

- NVIDIA card: ONNX Runtime Java has a CUDA build (`onnxruntime_gpu`), a one-line dependency swap.
- Any GPU, including Intel or AMD integrated graphics: OpenCV's DNN module in JavaCV can target OpenCL, which covers YuNet and other models OpenCV can load. DirectML (Windows, any GPU) works from ONNX Runtime in Python and C#, but from Java it may need a custom build; to verify before we rely on it.
- The processor picks the fastest available backend at start-up and records which one ran in the job JSON, so we can compare speeds in the demo.

**Where a job runs**

| Situation | Runs on | Why |
| --- | --- | --- |
| Preview of one frame | Visitor's browser (WebGPU, else WASM) | Instant feedback, no server round trip |
| Short video, small model, WebGPU available | Visitor's browser | Free, private, server stays idle |
| Long video, big model, or no WebGPU | Server: GPU if present, else CPU | Reliable for long runs |
| Color and Motion modes | Either | No model, already fast; the browser already has the color math |

The catch is that tracking and post-processing logic exists twice, in Java and in JavaScript. To keep them honest, both run on the checked-in `ball.mp4` fixture in CI and must produce matching CSVs. In the roadmap, the WebGPU preview fits Phase 1 alongside Faces, and full in-browser jobs fit Phase 2.

## Live feed and AR

**Live tracking falls out of the WebGPU work almost for free: swap the uploaded video for the camera, and keep the same detector, tracker and overlay.** AR is the next step on top: drawing tracking results onto the live camera view in ways that stick to the world.

**Live mode (webcam or phone camera, in the browser).**

- `getUserMedia` gives the page a camera stream. Each frame goes through the same in-browser detector and JavaScript tracker as an uploaded video, and a canvas over the video draws boxes, ids, labels and short motion trails.
- It works for every mode, including Color (the color math is already in the frontend). The mode gallery gets a source switch: Upload a video, or Use my camera.
- A Record button uses `MediaRecorder` to save the session as a video, and the CSV and JSON of what was tracked are saved alongside, so a live session becomes a normal job in the jobs list afterwards.
- Live extras that make it feel like a product: counters ("3 people, 1 dog"), a crossing line for counting cars, and an event log ("bird entered at 0:42"). This is the core of the earlier Livestream Session Report idea.
- Frame rate is set by the visitor's hardware: aim for detecting every frame on WebGPU and every 2nd to 5th frame on CPU, with the tracker filling the gaps.

**Live from other cameras (server side).** JavaCV's FFmpeg grabber can read RTSP and HTTP streams from IP cameras and phone camera apps, not just files. A `LiveSource` feeding the same Java `Detector` and `Tracker`, with results pushed to the browser over Server-Sent Events or a WebSocket, turns the server into a monitor for a fixed camera (a bird feeder, a street, a lab tank). Phone to laptop over WebRTC is possible too, but adds a lot of complexity.

**AR, in increasing difficulty.**

| Level | What the user sees | How | Works on |
| --- | --- | --- | --- |
| 1. Overlay AR | Boxes, labels, trails and face blur drawn on the live camera image | Canvas over the video, from Live mode | Any browser with a camera |
| 2. Effects AR | Filters that follow a tracked thing: a highlight that sticks to a bird, a label that follows a car, a privacy blur that follows faces | Same tracks, nicer drawing (WebGL or Three.js) | Any modern browser |
| 3. World AR | Labels pinned in 3D space that stay put as the phone moves, distance to objects | WebXR `immersive-ar` with hit testing (Three.js or A-Frame) | Chrome on Android with ARCore; iPhone Safari support is limited, so check before relying on it |
| 4. Assistive AR | Spoken or haptic cues about what is around you | Tracking plus depth plus audio, as in the earlier AR Navigation doc | Native app territory; out of scope for this class |

Roadmap fit: Live mode is a natural Phase 2 item once the in-browser detector exists; Levels 1 and 2 come with it. Level 3 is a Phase 3 stretch. Level 4 stays a separate project.

This builds on our earlier write-ups (private Google Docs in Mason's Drive): "Livestream Session Report App" (live detection, event log, end-of-session report; there the MVP was a native app, here the browser gets us a first version with no app store), "AR Navigation and Backend Plan" (Level 4, and its endpoints already reuse jobRunner, jobStore and the processor), and "Hardware and Stretch Ideas" (live webcam mode, and a pan-tilt servo tracker that would point a camera at whatever Live mode is tracking).

## Recommended direction and roadmap

Build the hybrid in three phases after Wave 6, Java first, so each phase is a finished, demoable product and the Python sidecar is only added if we get to the stretch modes.

![Phased roadmap: Phase 1 Foundation (interfaces, TrackingApp, mode catalog, gallery UI, Motion, Click to track, Faces), Phase 2 Model modes (ONNX Runtime and RF-DETR, Objects, Cars, Animals, ByteTrack, preview boxes, results player, annotated MP4), Phase 3 Stretch (Python sidecar, Bugs, SAM 2, species naming, MegaDetector, face blur)](img/multiModeTracking-roadmap.png)

Phase 1 needs no machine learning dependency at all (OpenCV is already in the pom), which makes it a safe first step that still changes what the app is. Phase 2 is where it becomes a real multi-object tracker, and where Live mode lands. Phase 3 is the wow factor.

The work splits cleanly between two people and lines up with PR categories: Drew could own processor work (interfaces, detectors, ByteTrack, ONNX) and Mason the server and frontend (mode catalog, gallery, preview, results player, WebGPU and Live mode), meeting at the CSV and JSON format, which should be agreed first.

**Open questions for the planning session**

- Which machine runs jobs for the demo, and which GPU does it have (NVIDIA, AMD, Intel integrated)? This decides the server-side GPU path.
- Does the professor want the core to stay in Java? If yes, the hybrid is right; if not, Option B is faster to build.
- Which demo videos? We need one each for faces, cars, an animal or bird, and ideally bugs.
- Keep `VideoSummaryApp` forever for compatibility, or move Color onto `TrackingApp` and retire it once the frontend uses modes?
- Are we comfortable with a Python service in the deploy, or should Phase 3 stay a local-only extra?

## Sources

- [Ultralytics license page](https://www.ultralytics.com/license)
- [RF-DETR (Roboflow)](https://github.com/roboflow/rf-detr)
- [MegaDetector model zoo (Microsoft)](https://microsoft.github.io/MegaDetector/model_zoo/)
- [Pytorch-Wildlife model zoo](https://microsoft.github.io/Pytorch-Wildlife/model_zoo/)
- [Roboflow trackers docs](https://trackers.roboflow.com/latest/)
- [YuNet face detector (OpenCV Zoo)](https://huggingface.co/opencv/face_detection_yunet)
- Licenses for MediaPipe, OWLv2, Grounding DINO, SAM 2, ONNX Runtime, DJL, ByteTrack and DeepSORT are from memory and should be confirmed on their repos before we commit to them.
