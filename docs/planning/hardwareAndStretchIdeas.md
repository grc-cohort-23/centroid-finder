# Centroid Finder: Hardware and Stretch Ideas

Brainstorm from 2026-11-24, condensed for both agents. The original is a private Google Doc in Mason's Drive ("Centroid Finder: Hardware and Stretch Ideas"). Same file in both repos, on `next` only.

> **Status:** ideas, not a plan. Nothing here is scheduled. When one is picked, it gets tasks in [`nextBacklog.md`](nextBacklog.md) first. Mason, 2026-12-02: no thermal camera or rig for now; the iPhone 14 Pro LiDAR plan ([`lidarDepthCapturePlan.md`](lidarDepthCapturePlan.md)) is the hardware focus.

The core idea worth protecting: **a color centroid is a cheap, fast position sensor.** Anything that turns "where is the blob" into motion, sound, location or a measurement is fair game.

## Hardware we could link

Rough 2026 prices in USD.

| Hardware | What it adds | Cost | How it connects |
|---|---|---|---|
| USB webcam | live video instead of uploads; easiest first step | $20-60 | JavaCV `VideoCapture`, or `getUserMedia` in the browser |
| Raspberry Pi + Camera Module 3 | standalone tracker running the backend | $60-110 | MJPEG stream or CSV rows over Wi-Fi |
| ESP32-CAM | very cheap wireless camera, many per room | $8-15 | MJPEG over Wi-Fi |
| Action cam (GoPro) | high fps plus GPS/IMU telemetry in the MP4 (GPMF) | $150-400 | upload MP4s; parse the telemetry track |
| Phone camera | free, slow motion, GPS-tagged files | $0 | upload, or IP camera app |
| Small camera drone | aerial tracking, "drone follows the object" | $100-500 | recorded flights; Tello-style SDK over Wi-Fi |
| High-fps camera (240+ fps) | fast physics, visual microphone | $0-300+ | upload files |
| Thermal camera | track heat instead of color | $150-300 | map temperature to a "color" |
| Arduino | servos, motors, LEDs from centroid data | $10-30 | USB serial (jSerialComm) |
| Raspberry Pi 5 / Jetson Orin Nano | on-board brain, GPU for ML | $60-500 | runs the backend; CUDA/ONNX on Jetson |
| Flipper Zero | IR / sub-GHz / GPIO trigger device | $170-200 | zone entered, fire an IR command (own devices only) |
| Pan-tilt servo kit | camera turns to keep the object centered | $15-40 | Arduino or Pi; error from frame center to servo angles |
| Small wheeled robot | follows or flees a color | $40-120 | centroid x steers, blob size sets speed |
| Lasers / LEDs / IR LEDs as markers | reliable, known colors; IR works in the dark | $5-20 | stick on the tracked object |
| IMU (MPU-6050, BNO085) | accel and gyro to fuse with camera motion | $5-25 | I2C on Arduino or Pi |
| Mic or mic array | ground truth for the visual microphone; sound direction | $10-70 | USB or I2S, synced timestamps |

## Software and data ideas

- **Metadata extraction:** EXIF and MP4 metadata (time, device, GPS atoms), GoPro GPMF and DJI telemetry joined to the CSV by timestamp, a map pin, and a "metadata stripped" flag. (Wave 6 shipped a first metadata page.)
- **Live and multi-target tracking:** webcam or MJPEG input with centroids pushed over WebSockets or SSE; several target colors at once; multiple blobs with simple id tracking; HSV thresholds.
- **Visualization and physics:** trajectory overlay and heatmap; speed and acceleration from a known scale; fit a parabola to estimate gravity, pendulum period, car speed; Kalman smoothing; export with an annotated video.

## Stretch goals (realistic with a few weeks)

Pan-tilt auto tracker; color-following robot; location dashboard for a batch of MP4s; sports or physics lab mode with a printable report; thermal mode; IR or Flipper trigger zones; IMU sensor-fusion demo; public hosting.

## Near-impossible ideas (moonshots)

Visual microphone (audio from tiny vibrations in high-speed video); geolocating a video from sun, shadows and skyline; real-time drone following; 3D position from two or more calibrated cameras; heart rate from skin color (rPPG); motion amplification (Eulerian video magnification); LED data link; swarm robots with an overhead camera as GPS; self-calibrating scale from a known object.

## Ethics and legal

- Location data is personal data: only analyze videos we filmed or have permission for; offer a "strip metadata" button.
- Visual microphone can count as eavesdropping (Washington and California need all-party consent): test only with our own sounds.
- Flipper Zero and radio tools: our own devices only.
- Drones: FAA rules (registration, TRUST test, under 400 ft, line of sight, not over people) and campus policy.
- Lasers: class 2 or lower, never at eyes, people or aircraft.

## Suggested first three steps (from the original doc)

1. Metadata extractor (partly done in Wave 6).
2. Live webcam mode (now Live mode in the Multi-Mode plan, Phase 2).
3. Pan-tilt tracker prototype (about $30).
