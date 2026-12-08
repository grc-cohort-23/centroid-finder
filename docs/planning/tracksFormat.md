# Tracks CSV and summary JSON format

Task M1-D1 in `TASKS-next.md`. Agreed by Mason on 2026-12-03 (header row, no rows for empty frames, file names below). Same file in both repos (`onjamm/centroid-finder` and `sabinMas/centroid-finder-frontend`) at `docs/planning/tracksFormat.md`; change both together. Drew's sign-off is recorded in the PR.

Every tracking mode (Color, Motion, Click to track, Faces, Objects, Cars, Animals, Bugs) writes the same two files, so the server, the frontend and the in-browser (WebGPU) path all read one format.

## What stays as it is

The legacy color CSV is **not** replaced. `VideoSummaryApp <video> <csv> <RRGGBB> <threshold>` keeps writing `timestamp,x,y` with no header, one row per sampled frame, `-1,-1` when nothing matches, and a request to `/process` with no `mode` still produces it at `results/<jobId>.csv`. The format below is for jobs started with a `mode`.

## Files

| File | Name | Where | Written by |
|---|---|---|---|
| Tracks CSV | `<jobId>.tracks.csv` | `results/`, served at `/results/<jobId>.tracks.csv` | `TrackingApp` (and the browser path, uploaded as a finished job) |
| Summary JSON | `<jobId>.summary.json` | `results/`, served at `/results/<jobId>.summary.json` | same |

## Tracks CSV

UTF-8, `\n` line endings, comma separated, **one header row**, then one row per track per sampled frame. A frame with no detections has **no rows** (use `frames_sampled` in the summary to tell "nothing found" from "never processed"). Rows are ordered by `frame`, then by `track_id`.

```csv
timestamp,frame,track_id,label,confidence,x,y,box_x,box_y,box_w,box_h
0.00,0,1,car,0.91,412,288,360,250,104,76
0.00,0,2,person,0.84,120,300,98,240,44,120
0.10,1,1,car,0.90,418,289,366,251,104,76
```

| Column | Type | Meaning |
|---|---|---|
| `timestamp` | decimal, exactly 2 places | Seconds from the start of the video, same as the legacy CSV. |
| `frame` | integer ≥ 0 | Index of the sampled frame in the video (0 = first frame of the video, not the n-th sample), so rows can be matched to the decoded frame. |
| `track_id` | integer ≥ 1 | Stable for one object across frames within one job. Never reused in a job. Ids start at 1. |
| `label` | text, no commas or quotes | Class name (`car`, `person`, `face`, `motion`), or `target` for Color and Click to track. Lowercase. |
| `confidence` | decimal, 2 places, 0.00 to 1.00 | Detector score. Modes without a score (Color, Motion, Click to track) write `1.00`. |
| `x`, `y` | integers (pixels) | Centroid, rounded down like the legacy CSV. Origin is the top-left of the frame; x grows right, y grows down. |
| `box_x`, `box_y`, `box_w`, `box_h` | integers (pixels) | Bounding box: top-left corner, then width and height. Clamped inside the frame. For Color mode it is the bounding box of the largest group's pixels. |

Coordinates are in the pixels of the **decoded video frame** (after rotation is applied), not the size of any preview image. The summary says what that size is.

## Summary JSON

```json
{
  "version": 1,
  "mode": "faces",
  "params": { "confidence": 0.4, "fps": 10 },
  "video": { "width": 1280, "height": 720, "duration": 20.0 },
  "sampling": { "fps": 10, "frames_sampled": 200 },
  "tracks": [
    { "id": 1, "label": "face", "first_seen": 0.0, "last_seen": 12.4, "frames": 125, "avg_confidence": 0.88 }
  ],
  "counts": { "face": 2 },
  "backend": "cpu",
  "annotated_video": null
}
```

- `version` is `1` now; a reader that sees another number should show an error, not guess.
- `mode` is the catalog id. `params` echoes the validated parameters the job ran with.
- `tracks[].frames` is the number of CSV rows for that track; `first_seen` and `last_seen` are seconds. `counts` has one entry per label with the number of distinct tracks (a car seen for 5 s counts once).
- `backend` is where the detector ran (`cpu`, `cuda`, `opencl`, `webgpu`), so speeds can be compared in the demo.
- `annotated_video` is a result file name or `null`.
- `crossings` is present only when the cars mode was given a counting line (`--line x1,y1,x2,y2`); without a line the key is left out, so version 1 readers are unaffected. It has `line` (the line as given), `left_to_right` and `right_to_left` (how many times a track's center crossed the line in each direction) and `by_label` (the same two numbers per label). Directions are relative to the line: looking from its first point towards its second on the screen, `left_to_right` means moving from the line's left-hand side to its right-hand side. A line drawn from the bottom of the frame to the top (`60,119,60,0`) has the screen's left half on its left, so something moving rightwards counts as `left_to_right`. A crossing counts only when the move passes through the line between its end points, and a track that wobbles over the line counts every crossing.
- Fields can be added in later versions without a version bump if old readers can ignore them; renaming or removing one needs a new `version`.

## Errors and exit codes

Unchanged from the JAR contract: exit 0 means both files were written. New: **7** = a model file is missing or failed to load (M1-B2). Error text goes to stderr, same as today.

## Who reads this

| Reader | Task |
|---|---|
| Java writers: `TrackingApp`, detectors and trackers | M1-B1, M1-B2 and the mode tasks |
| Server: serves the files, stores `mode` on the job | M1-B4 |
| Frontend: results list, per-track export, results player | M1-F3, M2-F2 |
| Browser path: writes the same files from a JS tracker | M1-F4, M2-F3 |
| Depth mode: extends the idea to 3D in `tracks3d.csv` | D-B6 |
