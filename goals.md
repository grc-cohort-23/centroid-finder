# Goals

Theme: **Motion analysis.** Right now our project finds where one colored object is in each frame. We want to turn that into understanding how things move: how fast, which way, and where several objects are heading.

## Easy: Speed and direction (done Dec 4)
For a tracked object, figure out how fast it is moving and which direction it is going in each frame.
- New Java class that takes the `seconds,x,y` results and adds `speed` (pixels per second) and `direction` columns
- Skip frames where the object wasn't found (no speed across a gap)
- The API returns the new columns with the job results
- The frontend shows the speed next to the video

**Status: done.** Tested end to end on the 8-minute `ensantina.mp4` video (11,477 frames, about 9 seconds to process).
- Java: `SpeedDirectionCalculator` does the math and `SpeedDirectionApp` runs it from the JAR
- Speed is in pixels per second; direction is in degrees (0 = right, 90 = up); `-1` means no value
- Server: after the JAR, it runs `SpeedDirectionApp`, so every job's CSV is `seconds,x,y,speed,direction`
- Frontend: a `SPEED` readout under the video, like `33.7 px/s ↙ 225°`

## Goal: Track multiple objects at once
Track up to 3 objects of the same color in one video, and keep the same ID for each object from frame to frame while the objects stay apart.
- New Java tracker class that keeps the 3 largest groups `DfsBinaryGroupFinder` already finds, instead of only the largest one
- Ignore very small groups (a minimum size) so a few noisy pixels don't count as an object
- After all frames are processed, go through them in order and give each object the ID of the closest object in the previous frame
- If the closest object is too far away (a set distance), treat it as a new object, so objects that show up partway through or leave the screen get handled
- Known limit: when two objects touch or cross, they merge into one group and their IDs might swap afterwards
- Backup plan: if matching IDs gets stuck, track two objects of different colors instead (each color is one object, so no matching is needed)
- The API returns each object's ID and position with the job results
- The frontend draws each object's path in its own color

**Status: switched to the backup plan (Dec 4).** ID matching wasn't started by the Dec 4 cutoff, so we track two objects of different colors instead. The JAR runs once per color, and a new Java merger combines the two results into `seconds,id,x,y`. A step-by-step how-to was shared in the group chat.
- Known limit of the backup plan: each color must appear only once in the video. The tracker follows the biggest group of pixels near the color, so if a second object of the same color shows up, the path jumps to it.
- Known limit: when another object passes in front, only part of the tracked object is visible, so its center seems to move even if it doesn't. When it's fully hidden, that frame is "not found" (`-1,-1`). We saw both in the balloon sample video; the results page marks these moments as suspect jumps.

## Stretch: Predict paths and warn about collisions
Use each object's speed and direction to guess where it will be in the next few seconds, and warn when two objects are going to get too close.
- Project each object's position forward using its current speed and direction
- Flag a warning when two predicted positions come closer than a set distance
- The API returns the warnings (time and which objects) with the job results
- The frontend shows predicted paths and highlights warnings in red

**Status: only if the main goal is done first.**

## Impossible: Real air traffic control
A live system that tracks hundreds of planes from radar or camera feeds in real time, predicts every flight path, and sends safety alerts before planes get too close.

## Who does what
Due Dec 6.

**First (all three, together):** agree on the exact data formats so everyone can work at the same time.
- Speed CSV: `seconds,x,y,speed,direction`
- Multi-object CSV: `seconds,id,x,y`
- Warnings: `seconds,idA,idB`

**Person 1 (Paris): Easy goal, then Stretch goal (Java)** (Easy goal done, including its server and frontend parts)
- New class that adds `speed` and `direction` to the `seconds,x,y` rows, skipping gaps
- JUnit tests for it
- Stretch: new class that projects positions forward and flags objects that get too close, with tests

**Part 2 Persons 2 and 3 (Nadia and Jessica), working as partners:**

*Main goal, multi-object tracker (Java)*
- New tracker that keeps the 3 largest groups, with a minimum group size
- ID matching: closest object in the previous frame, new ID if it's too far away
- Make the JAR write the multi-object CSV
- JUnit tests for it
- If ID matching is stuck by Dec 4, switch to the backup plan (two different colors)
- Update Dec 4: switched to the backup plan; follow the how-to from the group chat

**Part 3 Persons 1, 2, and 3 (Paris, Nadia, and Jessica), working as partners:**
*API and frontend*
- Server returns speed/direction, object IDs and positions, and warnings with the job results
- Frontend shows speed next to the video, each object's path in its own color, and later predicted paths with red warnings
- Test with hand-written sample CSVs until the JAR changes are ready

**Update Dec 5: new split for the main goal (two-color backup plan)**, agreed by Paris and Nadia on a call. Steps are from the how-to.
- Nadia: Steps 1–2, the Java merger (`MultiObjectCsvMerger`) and `MultiObjectApp`, with tests
- Paris: Step 3, the server runs a two-color job; Step 4, the frontend draws each object's path in its own color
- Jessica: final check (run `balls.mp4` through the whole app with the how-to's done checklist) and polish (README, "who did what", demo GIF)
- Test video: `balls.mp4` (not committed), green `0f4f31` and orange `651903`, threshold 30

**Checkpoints**
- Dec 3: Easy goal working end to end (done Dec 4)
- Dec 5: Main goal working end to end (two-color backup plan)
- Dec 6: Stretch goal if there's time, plus README and GIF (see `polish.md`)
