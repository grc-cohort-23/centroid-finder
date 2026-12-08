/**
 * Mode catalog.
 *
 * Each entry describes one processing mode that the server can run.
 * The catalog is returned by GET /api/modes (behind the `modes` feature flag).
 *
 * Fields:
 *   id          — machine key used in POST /process?mode=<id>
 *   name        — display name
 *   description — one line, shown in the mode gallery
 *   speed       — 'fast' | 'medium' | 'slow'
 *   experimental — true while the mode is not yet demo-ready
 *   license     — SPDX id of the external model/library, or null for our own code
 *   params      — ordered list of accepted query parameters with validation rules
 */

const MODES = [
  {
    id: 'color',
    name: 'Color',
    description: 'Tracks the largest group of pixels matching a chosen color.',
    speed: 'fast',
    experimental: false,
    license: null,
    params: [
      {
        name: 'targetColor',
        type: 'color',
        required: true,
        description: 'Target color as a 6-digit hex string (RRGGBB, no #).',
      },
      {
        name: 'threshold',
        type: 'integer',
        required: true,
        min: 0,
        max: 441,
        description: 'Maximum RGB distance from the target color (0–441).',
      },
    ],
  },
  {
    id: 'motion',
    name: 'Motion',
    description: 'Detects and tracks moving objects using background subtraction.',
    speed: 'medium',
    experimental: true,
    license: 'Apache-2.0',
    params: [],
  },
  {
    id: 'faces',
    name: 'Faces',
    description: 'Detects and tracks human faces using the YuNet model.',
    speed: 'slow',
    experimental: true,
    license: 'MIT',
    params: [],
  },
  {
    id: 'click',
    name: 'Click to Track',
    description: 'Tracks an object inside a bounding box drawn on the first frame.',
    speed: 'medium',
    experimental: true,
    license: 'Apache-2.0',
    params: [
      {
        name: 'box',
        type: 'box',
        required: true,
        description: 'Bounding box on the first frame as x,y,w,h integers (comma-separated).',
      },
    ],
  },
  {
    id: 'objects',
    name: 'Objects',
    description: 'Detects and tracks everyday objects using RF-DETR (80 COCO classes).',
    speed: 'slow',
    experimental: true,
    license: 'Apache-2.0',
    params: [
      {
        name: 'classes',
        type: 'classes',
        required: false,
        description: 'Comma-separated COCO class names to track (e.g. person,car). Omit to track all 80 classes.',
      },
      {
        name: 'confidence',
        type: 'float',
        required: false,
        min: 0,
        max: 1,
        description: 'Minimum detection confidence from 0 to 1 (default 0.4).',
      },
    ],
  },
  {
    id: 'cars',
    name: 'Cars',
    description: 'Detects and tracks vehicles using RF-DETR (bicycle, car, motorcycle, bus, truck). Optionally counts crossings of a line.',
    speed: 'slow',
    experimental: true,
    license: 'Apache-2.0',
    params: [
      {
        name: 'confidence',
        type: 'float',
        required: false,
        min: 0,
        max: 1,
        description: 'Minimum detection confidence from 0 to 1 (default 0.4).',
      },
      {
        name: 'line',
        type: 'line',
        required: false,
        description: 'Counting line as x1,y1,x2,y2 whole-number pixel coordinates (two different points). When given, the summary includes a crossings object with left_to_right and right_to_left counts per label.',
      },
    ],
  },
  {
    id: 'animals',
    name: 'Animals',
    description: 'Detects and tracks the ten COCO animal classes using RF-DETR.',
    speed: 'slow',
    experimental: true,
    license: 'Apache-2.0',
    params: [
      {
        name: 'confidence',
        type: 'float',
        required: false,
        min: 0,
        max: 1,
        description: 'Minimum detection confidence from 0 to 1 (default 0.4).',
      },
    ],
  },
];

export function getModes() {
  return MODES;
}

export function getMode(id) {
  return MODES.find((m) => m.id === id) ?? null;
}
