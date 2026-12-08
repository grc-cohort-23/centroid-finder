#!/usr/bin/env bash
# Downloads the model files the tracking modes need into processor/models/ (or $MODELS_DIR).
# Model files are never committed: this script is how a fresh checkout, CI and the Docker image
# get them. Each file is checked against a SHA-256 hash, and a file that is already there and
# matches is left alone, so the script is safe to run again.
#
# Models:
#   face_detection_yunet_2023mar.onnx  the YuNet face detector (MIT license), used by --mode faces.
#   Source: https://github.com/opencv/opencv_zoo/tree/main/models/face_detection_yunet
#   rfdetr-nano.onnx  the RF-DETR Nano object detector (Apache 2.0, by Roboflow), used by --mode objects.
#   About 113 MB. It is Roboflow's COCO weights exported to ONNX with the rfdetr package; how it was made,
#   its input and output layout and the license text are in the release it is downloaded from:
#   https://github.com/sabinMas/centroid-finder-final/releases/tag/models-rfdetr-nano-1

set -euo pipefail

MODELS_DIR="${MODELS_DIR:-$(cd "$(dirname "$0")/.." && pwd)/models}"
mkdir -p "$MODELS_DIR"

# fetch <file name> <url> <sha256>
fetch() {
  local name="$1" url="$2" expected="$3" target="$MODELS_DIR/$1"
  if [ -f "$target" ] && [ "$(sha256sum "$target" | cut -d' ' -f1)" = "$expected" ]; then
    echo "ok    $name (already downloaded)"
    return
  fi
  echo "fetch $name"
  curl -fsSL --retry 3 -o "$target.part" "$url"
  local actual
  actual="$(sha256sum "$target.part" | cut -d' ' -f1)"
  if [ "$actual" != "$expected" ]; then
    rm -f "$target.part"
    echo "error $name: SHA-256 is $actual, expected $expected" >&2
    exit 1
  fi
  mv "$target.part" "$target"
  echo "ok    $name"
}

fetch face_detection_yunet_2023mar.onnx \
  https://github.com/opencv/opencv_zoo/raw/main/models/face_detection_yunet/face_detection_yunet_2023mar.onnx \
  8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4

fetch rfdetr-nano.onnx \
  https://github.com/sabinMas/centroid-finder-final/releases/download/models-rfdetr-nano-1/rfdetr-nano.onnx \
  f766cf999676913407889c57f3d506c176b6c3a975d0b2fdab240dd1ae0e64be
