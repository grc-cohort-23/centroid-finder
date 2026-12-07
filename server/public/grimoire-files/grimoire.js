import { GrimoireGestures } from "./grimoire-gestures.js";
import { drawPalmGrimoire } from "./grimoire-book.js";
import { showScreenSpell } from "./grimoire-screen.js";
import { drawEditionCover } from "./grimoire-editions.js";
import {
  FilesetResolver,
  HandLandmarker,
} from "https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision/vision_bundle.mjs";

const video = document.querySelector("#video");
const input = document.querySelector("#videoInput");
const overlay = document.querySelector("#handOverlay");
const pen = overlay.getContext("2d");
const trialResult = document.querySelector("#trialResult");
const cameraButton = document.querySelector("#cameraButton");
const newPlayerButton = document.querySelector("#newPlayer");

let handLandmarker;
let gesture = new GrimoireGestures();
let visibleBooks = [];
let videoUrl = null;
let lastDetectionTime = -Infinity;
let startNewSegment = true;
let attempt = 0;

const palmTrail = [];
const fingers = [
  { joints: [1, 2, 3, 4], color: "#fbbf24" },
  { joints: [5, 6, 7, 8], color: "#22d3ee" },
  { joints: [9, 10, 11, 12], color: "#f472b6" },
  { joints: [13, 14, 15, 16], color: "#4ade80" },
  { joints: [17, 18, 19, 20], color: "#a855f7" },
];

const cameraStage = video.closest(".camera-stage, .grimoire-camera-stage");
cameraStage.classList.add("grimoire-camera-stage");


const rankBadge = document.createElement("div");
rankBadge.className = "grimoire-rank-badge";
rankBadge.hidden = true;

const rankLetter = document.createElement("strong");
const rankLabel = document.createElement("span");
rankLabel.textContent = "RANK";

rankBadge.append(rankLetter, rankLabel);
cameraStage.append(rankBadge);

function updateRankBadge(book) {
  const rank = book?.spell?.rank;
  rankBadge.hidden = !rank;
  if (!rank) return;

  if (rankLetter.textContent !== String(rank)) {
    rankLetter.textContent = rank;
  }

  const color = book.spell.color ?? "#ba9cff";
  if (rankBadge.style.getPropertyValue("--rank-color") !== color) {
    rankBadge.style.setProperty("--rank-color", color);
  }
}

const skillPanel = document.createElement("aside");
skillPanel.className = "grimoire-skill-panel";
skillPanel.hidden = true;
skillPanel.setAttribute("aria-live", "polite");

const skillLayout = document.createElement("div");
skillLayout.className = "grimoire-skill-layout";
cameraStage.before(skillLayout);
skillLayout.append(cameraStage, skillPanel);
const gestureHint = document.createElement("p");
gestureHint.id = "gestureHint";
gestureHint.lang = "en";
gestureHint.dir = "ltr";
gestureHint.setAttribute("role", "status");
gestureHint.hidden = true;
skillLayout.after(gestureHint);

function updateGestureHint(book) {
  gestureHint.hidden = !video.srcObject;
  if (gestureHint.hidden) return;

  let message = "Open your palm to summon your grimoire.";
  let pose = "palm";

  if (book?.missingSince != null) {
    message = "Bring your hand back before the grimoire disappears.";
  } else if (book?.closed) {
    message = "Open your palm to reopen the grimoire.";
  } else if (book) {
    message = "Make a fist to close the grimoire.";
    pose = "fist";
  }

  gestureHint.dataset.pose = pose;

  if (gestureHint.textContent !== message) {
    gestureHint.textContent = message;
  }
}
let shownBook;
let shownPage;

function showBookSkills(book) {

    updateRankBadge(book);
  
    
  if (!book) {
    skillPanel.hidden = true;
    shownBook = undefined;
    shownPage = undefined;
    return;
  }

  const page = book.page ?? 0;
  if (shownBook === book && shownPage === page) return;

  shownBook = book;
  shownPage = page;

  const spell = book.spell;
  const element = spell.attribute;
  const pages = [
    [
      "Book Profile",
      spell.title,
      `${element} · Rank ${spell.rank}`,
      [["Mastery", 60]],
    ],
    [
      "Attack Skill",
      `${element} Strike`,
      "Energy cost · 30 MP",
      [
        ["Power", 85],
        ["Control", 65],
      ],
    ],
    [
      "Defense Skill",
      `${element} Guard`,
      "Duration · 8 seconds",
      [
        ["Defense", 75],
        ["Control", 80],
      ],
    ],
  ];

  const [label, title, details, stats] = pages[page] ?? pages[0];

  const caption = document.createElement("small");
  caption.textContent = `${label} · ${page + 1}/${pages.length}`;

  const heading = document.createElement("h2");
  heading.textContent = title;

  const description = document.createElement("p");
  description.textContent = details;

  skillPanel.replaceChildren(caption, heading, description);
  skillPanel.style.setProperty("--skill-color", spell.color ?? "#ba9cff");
  skillPanel.dataset.book = spell.title.toLowerCase().replaceAll(" ", "-");

  for (const [name, value] of stats) {
    const row = document.createElement("label");
    row.textContent = `${name} · ${value}/100`;

    const bar = document.createElement("progress");
    bar.max = 100;
    bar.value = value;

    row.append(bar);
    skillPanel.append(row);
  }

  skillPanel.hidden = false;
}

window.addEventListener("keydown", (event) => {
  if (event.key !== "ArrowRight" && event.key !== "ArrowLeft") return;
  if (!video.srcObject || visibleBooks.length === 0) return;

  event.preventDefault();

  const book = visibleBooks[0];
  const currentPage = book.page ?? 0;
  const direction = event.key === "ArrowRight" ? 1 : -1;
  const nextPage = Math.max(0, Math.min(2, currentPage + direction));

  if (nextPage === currentPage) return;

  book.previousPage = currentPage;
  book.page = nextPage;
  book.flippedAt = performance.now();
});

function setStatus(message) {
  if (trialResult.textContent !== message) {
    trialResult.textContent = message;
  }
}

function resetTrail() {
  attempt += 1;
  gesture = new GrimoireGestures();
  visibleBooks = [];
  showBookSkills();
  updateGestureHint();
  palmTrail.length = 0;
  startNewSegment = true;
  lastDetectionTime = -Infinity;
  pen.clearRect(0, 0, overlay.width, overlay.height);
}

function stopCamera() {
  const stream = video.srcObject;
  if (!stream) return;

  video.pause();

  for (const track of stream.getTracks()) {
    track.stop();
  }

  video.srcObject = null;
  video.muted = false;
  cameraButton.textContent = "Start camera";
  setStatus("");
  resetTrail();
}

function drawPalmTrail() {
  pen.beginPath();

  for (const point of palmTrail) {
    const x = point.x * overlay.width;
    const y = point.y * overlay.height;

    if (point.startsSegment) {
      pen.moveTo(x, y);
    } else {
      pen.lineTo(x, y);
    }
  }

  pen.strokeStyle = "#a855f7";
  pen.lineWidth = overlay.width * 0.007;
  pen.lineCap = "round";
  pen.lineJoin = "round";
  pen.stroke();
}

function drawHandLine(hand, joints, color) {
  pen.beginPath();

  joints.forEach((joint, index) => {
    const x = hand[joint].x * overlay.width;
    const y = hand[joint].y * overlay.height;

    if (index === 0) {
      pen.moveTo(x, y);
    } else {
      pen.lineTo(x, y);
    }
  });

  pen.strokeStyle = color;
  pen.stroke();
}

function drawRecordedFrame(hand, now) {
  const { width, height } = overlay;

  pen.beginPath();
  pen.ellipse(
    width * 0.5,
    height * 0.5,
    width * 0.06,
    height * 0.06,
    0,
    0,
    Math.PI * 2
  );
  pen.strokeStyle = "#fbbf24";
  pen.lineWidth = width * 0.006;
  pen.stroke();

  if (!hand) {
    startNewSegment = true;
    drawPalmTrail();
    return;
  }

  const palm = [0, 5, 9, 13, 17].map((joint) => hand[joint]);
  const x = palm.reduce((sum, point) => sum + point.x, 0) / palm.length;
  const y = palm.reduce((sum, point) => sum + point.y, 0) / palm.length;

  palmTrail.push({ x, y, startsSegment: startNewSegment });
  startNewSegment = false;
  drawPalmTrail();

  pen.lineWidth = width * 0.005;
  drawHandLine(hand, [0, 1, 5, 9, 13, 17, 0], "#d8b4fe");

  for (const { joints, color } of fingers) {
    drawHandLine(hand, joints, color);

    pen.save();
    pen.shadowColor = color;
    pen.shadowBlur = width * 0.012;
    pen.fillStyle = "#fff";

    for (const joint of joints) {
      pen.beginPath();
      pen.arc(
        hand[joint].x * width,
        hand[joint].y * height,
        width * 0.005,
        0,
        Math.PI * 2
      );
      pen.fill();
    }

    pen.restore();
  }

  const radius = width * 0.045;

  pen.save();
  pen.translate(x * width, y * height);
  pen.rotate(now / 650);
  pen.lineWidth = Math.max(2, radius * 0.06);
  pen.shadowBlur = radius * 0.3;
  pen.strokeStyle = "#fbbf24";
  pen.shadowColor = "#fbbf24";
  pen.setLineDash([radius * 0.28, radius * 0.14]);
  pen.beginPath();
  pen.arc(0, 0, radius, 0, Math.PI * 2);
  pen.stroke();

  pen.setLineDash([]);
  pen.strokeStyle = "#c084fc";
  pen.shadowColor = "#c084fc";
  pen.rotate(Math.PI / 4);
  pen.strokeRect(-radius / 2, -radius / 2, radius, radius);
  pen.restore();
}

function drawHandFrame() {
  video.requestVideoFrameCallback(drawHandFrame);

  if (video.readyState < 2) return;

  const now = performance.now();
  if (now - lastDetectionTime < 28) return;
  lastDetectionTime = now;

  const { width, height } = overlay;
  if (width === 0 || height === 0) return;

  pen.clearRect(0, 0, width, height);
  const result = handLandmarker.detectForVideo(video, now);

  if (!video.srcObject) {
    drawRecordedFrame(result.landmarks[0], now);
    return;
  }

  const hands = result.landmarks;
  const handedness = result.handedness ?? result.handednesses ?? [];
  const labels = handedness.map((hand) => hand[0]?.categoryName);
  const books = gesture.update(hands, labels, width, height, now);
  visibleBooks = books;

  if (books.length > 0) {
    const titles = books.map(({ spell }) => spell.title).join(" / ");
    setStatus(
      `${titles} · Hands: ${hands.length} · Page: ${(books[0].page ?? 0) + 1}/3`
    );
  } else if (gesture.openHands > 0) {
    setStatus("Open palm detected. Hold it there…");
  } else if (hands.length > 0) {
    setStatus("Hand detected. Extend at least three fingers.");
  } else {
    setStatus("No hand detected. Bring your palm into view.");
  }

  const bookSize = Math.min(
    width * (books.length > 1 ? 0.3 : 0.42),
    height * 0.47
  );

  showBookSkills(books[0]);
  updateGestureHint(books[0]);
  for (const book of books) {
    const coverOnly = drawEditionCover(pen, book, bookSize, now);
    if (!coverOnly && !book.closed) {
      drawPalmGrimoire(pen, book, bookSize, now);
    }

    showScreenSpell(book, overlay);

    if (book.swipePosition) {
      pen.save();
      pen.fillStyle = "#00e5ff";
      pen.beginPath();
      pen.arc(book.swipePosition.x, book.swipePosition.y, 7, 0, Math.PI * 2);
      pen.fill();
      pen.restore();
    }
  }
}

video.addEventListener("loadedmetadata", () => {
  overlay.width = video.videoWidth;
  overlay.height = video.videoHeight;
});

input.addEventListener("change", () => {
  const file = input.files[0];
  if (!file) return;

  stopCamera();
  resetTrail();

  if (videoUrl) URL.revokeObjectURL(videoUrl);
  videoUrl = URL.createObjectURL(file);
  video.src = videoUrl;
  setStatus("");
});

video.addEventListener("seeking", () => {
  resetTrail();
  setStatus("");
});

video.addEventListener("ended", async () => {
  if (!handLandmarker || video.srcObject) return;

  const finishedAttempt = attempt;
  setStatus("Checking your attempt…");

  try {
    const response = await fetch("/grimoire/check-target", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ points: palmTrail }),
    });

    if (!response.ok) throw new Error("Target check failed");

    const { hit } = await response.json();
    if (attempt !== finishedAttempt || !video.ended) return;
    setStatus(hit ? "Target reached!" : "Try again!");
  } catch {
    if (attempt !== finishedAttempt || !video.ended) return;
    setStatus("Could not check your attempt.");
  }
});

newPlayerButton?.addEventListener("click", () => {
  if (!video.srcObject) return;

  resetTrail();
  setStatus("Hold an open palm to meet your grimoire.");
});

cameraButton.addEventListener("click", async () => {
  if (!handLandmarker) return;

  if (video.srcObject) {
    stopCamera();
    return;
  }

  cameraButton.disabled = true;
  input.disabled = true;

  try {
    const stream = await navigator.mediaDevices.getUserMedia({
      video: {
        width: { ideal: 480 },
        height: { ideal: 360 },
        frameRate: { ideal: 30 },
      },
      audio: false,
    });

    resetTrail();
    video.srcObject = stream;
    video.muted = true;
    await video.play();

    cameraButton.textContent = "Stop camera";
    setStatus("Hold one or both palms open.");
  } catch (error) {
    stopCamera();
    setStatus(`Camera could not start (${error.name}).`);
    console.error(error);
  } finally {
    cameraButton.disabled = false;
    input.disabled = false;
  }
});

cameraButton.disabled = true;
setStatus("Loading hand tracking…");

try {
  const vision = await FilesetResolver.forVisionTasks(
    "https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision/wasm"
  );

  handLandmarker = await HandLandmarker.createFromOptions(vision, {
    baseOptions: {
      modelAssetPath:
        "https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task",
    },
    runningMode: "VIDEO",
    numHands: 2,
  });

  cameraButton.disabled = false;
  setStatus("");
  video.requestVideoFrameCallback(drawHandFrame);
} catch (error) {
  setStatus("Hand tracking could not load. Refresh to retry.");
  console.error(error);
}
