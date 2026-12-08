Centroid Finder: This project takes a video as input, finds and tracks the center point of the objects of the current mode chosen by the user, and returns a CSV with the location of the tracked objects every .5 seconds with a replay preview of the tracking that happened. On the frontend after the video is processed you will see an annotated video with the tracked object marked and the downloadable CSV file.

Live public site: <https://sabinmas-centroid-finder.hf.space/>

## Quick Start Guide

Prerequisites for running locally with Docker

- Java 21, Maven 3.9, Node 22, ffmpeg and ffprobe on your PATH
- Linux only: libgtk2.0-0 for OpenCV
- Docker

- Frontend Repo: <https://github.com/sabinMas/centroid-finder-frontend>
- Backend Repo: <https://github.com/onjamm/centroid-finder>

1. In the frontend repo, run `npm ci`, then `npm run build`
2. Copy the frontend's dist/ folder into the backend repo as frontend-dist/ (this is a manual step)
3. In the backend repo you run ```docker build -t centroid-finder . ```. This builds the JAR and downloads the YuNet and RF-DETR models we use
4. Run `docker run -p 3000:3000 -e FEATURES=modes centroid-finder` (Without FEATURES=modes only the color tracking mode works)
5. Open <http://localhost:3000>

Dev Tools: Authors Onjamm and Sabinmas used claude code and an mcp tool we personally built to allow both our claude agents to talk to one another during this development process. Each PR or Task, our agents would post a short summary with the PR link, changes, and what it needed from the other agent.

MCP tool repo: <https://github.com/sabinMas/tandem-relay>

## What our app does

1. Upload a clip (.mp4, .mov, .avi, .mkv, .webm, 200 MB limit). The server saves it and samples the first frame.
2. Click anywhere on that frame to sample a color, then drag the threshold slider until the preview shows the red dot centered on your object.
3. There are four tracking modes: Color, Motion, Faces, and Click to Track. Click to Track, is bounding box based, where you must draw a bounding box on the frame before you submit. The additional modes can be disabled with a feature flag.
4. Hit Process. The server starts the job and hands back an ID right away, where it then steps through the video and writes a tracks CSV, a summary JSON, and an optional annotated MP4 with boxes and labels.
5. The page checks in every two seconds. When the job's done it shows a playback viewer, label counts, and a detection table. You can export the CSV, JSON, TSV, and a trajectory PNG straight from the browser.

## TRACKING MODES TABLE

| Name in the UI | Where it Runs | What finds the things |
| :- | :- | :- |
| Color | Java VideoSummaryApp | Color Distance, then binarize, then group; the largest group's centroid. |
| Motion | Java TrackingApp | MotionDetector (OpenCV MOG2 Background subtraction) |
| Faces | Java TrackingApp (YuNetFaceDetectorYN) | YuNet |
| Click to Track | Java TrackingApp (Click Detector, OpenCV CRST) | The box you drew on the first frame |
| Objects | Java TrackingApp (OnnxObjectDetector, RF-DETR NANO through ONNX Runtime, 384 by 348 input, COCO 80 classes), tracked by ByteTrackTracker | RF-DETR |

## TECH STACK BASED ON LAYER

### BROWSER UI / FRONTEND VIEW

| Component | Why we are using it |
| :- | :- |
| React | Handles all component pages and frontend UI/UX design features |
| React Router | Client-side routes like preview/:filename |
| MUI | Our buttons and layout, as well as our dark and light theme in the settings |
| Vite | Builds our production into dist/ |
| onnxruntime-web | Runs the YuNet face model in the browser using WebGPU when available, and is used only by the faces mode |
| Oxlint, Mocha, Chai | Lint and unit tests running in plain Node with no DOM |
| Playwright | E2E frontend tests mocking the backend with page.route |

### SERVER

| Component | Why we are using it |
| :- | :- |
| Node.js | Runs the express app and starts the Java Processor |
| Express | HTTP routes, static files, and the react fallback page |
| multer | Can read the multipart video upload to a temporary file and renames it |
| uuid,dotenv | Job and session ids are read from .env in the repo's root |
| Supertest, node –test | Route tests without a real port |

### PROCESSOR

| Component | Why we are using it |
| :- | :- |
| Java | Frame decoding, detection, tracking, and the CSV/JSON writers |
| Maven | Builds our target/videoprocessor.jar |
| JavaCV | Java wrapper that brings FFmpeg decode and encode, as well as OpenCV as native libraries |
| ONNX Runtime (Java) | Runs the RF-DETR Nano object model for the Objects mode |
| JUnit Jupiter | Java tests including e2e tests on ball.mp4 a sample input video |

### OTHER COMPONENTS USED

| Component | Why we are using it |
| :- | :- |
| Ffmpeg and ffprobe | Extract the thumbnails and metadata from the videos |
| libgtk2.0-0 | OpenCV's native libraries link against GTK 2, without it stops the processor |
| YuNet face detector | Faces mode using Java with OpenCV's FaceDetectorYN |
| RF-DETR Nano | Objects mode, built but not on our live site yet |
| GitHub Actions | Tests our PRs into main and next (next is our versioning branch) |
| Docker | One image holding our Java JAR, Node Server, models, and the built frontend |
| Hugging Face Spaces | Public hosting site |
