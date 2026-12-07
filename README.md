# Centroid Finder

![Centroid Finder tracking a salamander and showing its speed](docs/demo.gif)

Our project takes a video and tracks an object based on its color. It follows the object throughout the video and records its position over time. We also added the ability to calculate its speed and direction, and to track two different objects at the same time as long as they have different colors.

**Tech stack:** Java 21, JavaCV (FFmpeg), Maven, JUnit 5 · Node.js, Express, TypeScript, Vitest · Neon (PostgreSQL) · React, Vite, Cypress

The project has three parts:
- **`processor/`**: a Java program that does the video processing and builds `videoprocessor.jar`.
- **`server/`**: an Express + TypeScript server that implements the [Salamander API](https://github.com/auberonedu/salamander-api) by running the JAR, and keeps track of jobs in a Neon (PostgreSQL) database.
- **Frontend**: a React app in its own repo, [centroid-finder-frontend](https://github.com/pdunmire-pcd/centroid-finder-frontend). You pick a video and colors, start a job, and watch the tracked path and speed drawn over the video.

## How it works

For every frame of the video, the processor:
1. **Binarizes the frame.** Each pixel is compared to the target color using Euclidean distance in RGB. Pixels within the threshold become white (1), and everything else becomes black (0).
2. **Finds connected groups.** A depth-first search finds groups of white pixels that touch up, down, left, or right.
3. **Picks the largest group** and takes its centroid (the average x and y of its pixels).
4. **Writes one CSV row**: `seconds,x,y`. If no group is found, the row is `seconds,-1,-1`.

Frames are processed on several threads at once, but the rows are still written in frame order. On the 8-minute `ensantina.mp4`, this took processing from 77 s to about 6.5 s, with the same CSV output (see [`progress-parallel.md`](processor/docs/progress-parallel.md)). Groups whose centroid is in the top 30 rows of the frame are ignored, because the salamander videos have a dark strip along the top edge (see `TOP_MARGIN` in `VideoSummaryApp`).

### Speed and direction

The app calculates speed by comparing the object's position in the current frame to its position in the previous frame. It measures how far the object moved and divides that by the time between the frames. This gives us its speed in pixels per second. Direction tells us which way the object is moving based on the angle of its movement. It's in degrees, where 0 is right and 90 is up. A `-1` means there's no value, like on the first frame or right after the object wasn't found. If the object didn't move, its speed is 0 and its direction is `-1`.

### Tracking two objects

We made it possible to track two objects by giving each one a different color. This makes it easier for the application to tell them apart. It tracks each color separately and then combines the results into one file. Each object also gets its own ID so we know which results belong to which object.

### What the server does

The server manages the tracking process and tells the Java program which steps to run. The Java program does the actual tracking and calculations. The server makes sure each step happens in the right order, and if something goes wrong, it reports which step failed.

### Result CSV formats

None of the CSVs have a header row. `-1,-1` means the object wasn't found in that frame.

| Job | Columns | Example row |
|---|---|---|
| The JAR on its own | `seconds,x,y` | `0.040,153,199` |
| A normal job from the server | `seconds,x,y,speed,direction` | `0.040,153,199,100.0,0.0` |
| A two-color job from the server | `seconds,id,x,y` | `0.040,1,153,199` |

The frontend tells them apart by counting columns: 4 means a two-color result.

## Project structure

```
centroid-finder/
├── processor/          Java video processor (Maven project)
│   ├── src/main/       program code
│   ├── src/test/       JUnit 5 tests
│   ├── sampleInput/    a sample video and image (also where the test videos go)
│   ├── sampleOutput/   expected output for the sample image
│   └── scripts/        make-test-videos.sh
├── server/             Express + TypeScript server
│   ├── src/            routes, job stores, and their tests
│   └── schema.sql      the database's jobs table
├── docs/               demo.gif
├── .env.example        the settings the server needs (copy it to .env)
├── goals.md            our Easy / Goal / Stretch / Impossible goals
├── plan.md             design of the video processor
└── serverPlan.md       design of the server
```

## Requirements

- Java 21 and Maven
- Node.js
- ffmpeg, which the server uses for thumbnails, frames, and video details. On a Mac: `brew install ffmpeg`

## Video processor

All of these commands are run from `processor/`.

### Build

```
mvn package
```

This runs all the tests, then builds `target/videoprocessor.jar`. The JAR is large because it includes FFmpeg for every operating system, so it isn't committed.

### Run

```
java -jar target/videoprocessor.jar <inputPath> <outputCsv> <targetColor> <threshold>
```

Example, tracking the red-orange balloon in the sample video:

```
java -jar target/videoprocessor.jar sampleInput/bright_balloon_sample_video.mp4 output.csv FF4500 100
```

Or run it with Maven, without building the JAR:

```
mvn compile exec:java -Dexec.args="sampleInput/bright_balloon_sample_video.mp4 output.csv FF4500 100"
```

| Argument | Meaning |
|---|---|
| `inputPath` | the video file to read |
| `outputCsv` | where to write the CSV |
| `targetColor` | the color to track, as 6 hex digits in RRGGBB format (example: `FF4500`) |
| `threshold` | how close a pixel's color must be to the target color to count, as a whole number 0 or higher |

### Single images

`ImageSummaryApp` runs the same steps on one image. It writes `binarized.png` (the black-and-white image) and `groups.csv` (one `size,x,y` row per group, largest first):

```
mvn compile
java -cp target/classes io.github.nadia5129.centroidfinder.ImageSummaryApp sampleInput/squares.jpg FFA200 164
```

The output should match the files in `sampleOutput/`.

### Speed and direction, and merging two colors

The JAR's main class is `VideoSummaryApp`, so these two apps are run with `-cp` and their class name:

```
# add speed and direction to a seconds,x,y CSV
java -cp target/videoprocessor.jar io.github.nadia5129.centroidfinder.SpeedDirectionApp <inputCsv> <outputCsv>

# merge one seconds,x,y CSV per color into one seconds,id,x,y CSV (output file first)
java -cp target/videoprocessor.jar io.github.nadia5129.centroidfinder.MultiObjectApp <outputCsv> <inputCsv1> <inputCsv2>
```

Example, tracking both circles in a test video:

```
java -jar target/videoprocessor.jar sampleInput/test-red-blue.mp4 red.csv e53936 60
java -jar target/videoprocessor.jar sampleInput/test-red-blue.mp4 blue.csv 1d62e8 60
java -cp target/videoprocessor.jar io.github.nadia5129.centroidfinder.MultiObjectApp both.csv red.csv blue.csv
```

### Test videos

`scripts/make-test-videos.sh` makes three 10-second videos in `sampleInput/`, each with two colored circles that never overlap. It needs ffmpeg. Videos aren't committed, so run it once after cloning:

```
cd processor
bash scripts/make-test-videos.sh
```

| Video | Colors to track (threshold 60) |
|---|---|
| `test-red-blue.mp4` | red `e53936`, blue `1d62e8` |
| `test-green-orange.mp4` | green `2f7d33`, orange `fb8c00` |
| `test-purple-yellow.mp4` | purple `8e23a9`, yellow `fdd735` (yellow stops for 2 s, to check a speed of 0) |

## Server

### Setup

1. **Build the JAR** (see [Video processor](#video-processor)). The server runs this file to process videos.
2. **Make your `.env` file** in the project root, then fill in the values:
   ```
   cp .env.example .env
   ```
   | Setting | Meaning |
   |---|---|
   | `DATABASE_URL` | the Neon connection string. Get it from the team privately, and never commit it. |
   | `PORT` | the port the server runs on (3000 by default) |
   | `VIDEOS_DIR` | the full path to the folder with the videos, like `.../centroid-finder/processor/sampleInput` |
   | `RESULTS_DIR` | the full path to the folder the result CSVs go in (it's made for you if it doesn't exist) |
   | `JAR_PATH` | the full path to `processor/target/videoprocessor.jar` |

   Every setting except `PORT` is required. If one is missing, the server stops right away with a message saying which settings to set in `.env`.
3. **Install the packages** (from `server/`), once after cloning or pulling:
   ```
   npm install
   ```
4. **Optional: check the database connection** (from `server/`):
   ```
   npx tsx src/checkDb.ts
   ```
   The `jobs` table already exists in Neon. `server/schema.sql` has its `CREATE TABLE`, in case it ever needs to be made again (run it in Neon's SQL Editor).

### Run

From `server/`:

| Command | What it does |
|---|---|
| `npm run dev` | starts the server and restarts it when a file changes |
| `npm run build` then `npm start` | compiles the TypeScript into `dist/`, then runs it |

Then open `http://localhost:3000/api/health` to check it's up.

### Endpoints

From the Salamander API:

| Method and URL | What it does | Errors |
|---|---|---|
| `GET /api/videos` | lists the video file names in the videos folder | 500 |
| `GET /thumbnail/{filename}` | the video's first frame as a JPEG | 500 |
| `POST /process/{filename}?targetColor=ff0000&threshold=120` | starts processing a video, and sends back `{ "jobId": "..." }` with a 202 right away. Add `&secondColor=0000ff` to track a second object of another color. | 400, 500 |
| `GET /process/{jobId}/status` | `processing`, `done` (with a `result` link to the CSV), or `error` (with an `error` message) | 404, 500 |
| `GET /videos/{filename}` | the video file itself | 404 |
| `GET /results/{jobId}.csv` | a finished job's CSV (see [Result CSV formats](#result-csv-formats)) | 404 |

`POST /process` checks its input before starting a job, and sends a 400 if:
- `targetColor` (or `secondColor`, when it's given) isn't 6 hex digits (like `ff0000`)
- `threshold` isn't a whole number from 0 to 2147483647
- the file isn't a `.mp4` or `.mov`, or isn't in the videos folder

Extra endpoints for the frontend:

| Method and URL | What it does | Errors |
|---|---|---|
| `GET /api/videos/details` | each video with its status (`not-processed`, `processing`, `tracked`, or `error`), length, and size | 500 |
| `POST /api/videos` | uploads a video (form field `video`, up to 2 GB) | 400, 409 name taken, 413 too big, 415 not a video |
| `GET /frame/{filename}?t=2.5` | the frame at that many seconds, as a PNG | 400, 404, 500 |
| `GET /api/jobs` | every job, newest first | 500 |
| `GET /api/jobs/{jobId}` | one job | 404, 500 |
| `GET /api/health` | `{ "ok": true, "version": "..." }`, to check the server is up | none |

## Running the whole app

The frontend's start script runs the server and the frontend together.

1. Do the [server setup](#setup) above, including the JAR and `.env`.
2. Clone the frontend next to this repo, so the two folders sit side by side:
   ```
   git clone https://github.com/pdunmire-pcd/centroid-finder-frontend.git
   ```
   The script looks for this repo in a folder called `centroid-finder` next to the frontend. If yours has another name, set `BACKEND_DIR` to its `server/` folder when you start it.
3. From the frontend folder:
   ```
   npm install
   npm run dev
   ```
   This starts the server on port 3001 and the frontend at `http://localhost:5173`. Press `Ctrl+C` to stop both.

To try the frontend without the server, database or JAR, run `npm run dev:mock` instead. It uses sample data.

## Testing

| Part | Command | Notes |
|---|---|---|
| Video processor | `mvn test` (from `processor/`) | JUnit 5, using fakes instead of mocking libraries (169 tests) |
| Server | `npm test` (from `server/`) | Vitest. Uses a fake job store and a fake JAR runner, so it doesn't need the database or the JAR, but some tests use ffmpeg. (106 tests) |
| Frontend | `npm test`, `npx tsc -b`, `npm run lint` (from the frontend repo) | Vitest unit tests (332 tests), plus Cypress component tests with `npm run test:component` |

GitHub Actions runs the Java tests on every pull request to `main`.

## Known limits

1. The application can only track one object per color. If there are multiple objects with the same color, it might switch between them.
2. If something gets in front of the object, it can affect the tracking because the application might calculate the wrong center position. If the object is completely covered, it won't be detected.
3. In the two-object tracking mode, the video shows both objects, but the summary, chart, and table currently only display information for the first object.

## Design docs

- [`goals.md`](goals.md): our goals (Easy, Goal, Stretch, Impossible), what we finished, and why we switched to the backup plan
- [`plan.md`](plan.md): how the video processor is designed, and why
- [`serverPlan.md`](serverPlan.md): every endpoint, the design decisions (Express, TypeScript, Neon, ffmpeg), and open questions
- [`options.md`](options.md): the video libraries we compared, and why we chose JavaCV
- [`processor/docs/progress-parallel.md`](processor/docs/progress-parallel.md): how the parallel speed-up was built and checked

## Who did what


- **Jessica:**
    - **VideoSummaryApp:** I worked on the main Java application that processes the video, tracks the object in each frame, and saves the tracking results to a CSV file.
    - **Express Server Setup:** I set up the Express server using app.ts and index.ts. This provided the starting structure for the backend and allowed us to build additional routes as the project grew.
    - **Video List and Thumbnail Routes:** I created the routes that allow the frontend to retrieve the list of available videos and their thumbnail previews. These are used on the application's main page to display the videos.
    - **Database Connection Handling (PR #7):** I updated the server to handle database connection errors without crashing. Before this change, losing the database connection could cause the entire server to stop running. This made the backend more reliable.
- **Paris:**
    - **DFS Group Finder and Tests:** I wrote `DfsBinaryGroupFinder`, which finds the connected groups of pixels with a stack and sorts them biggest first. I also wrote most of its tests and the input checks, like null images and rows of different lengths.
    - **Maven and Video Processor Design:** I moved the project to Maven, compared video libraries in `options.md` (we picked JavaCV), and wrote `plan.md`. Then I built the pieces it describes: `ArgumentParser`, `CSVOutputWriter`, `JavaCVFrameReader`, and the JAR.
    - **Server Jobs:** I split the repo into `processor/` and `server/`, wrote `serverPlan.md`, and made `POST /process` start the JAR in the background and save the job's result when it finishes. I also added the checks that reject a bad color, threshold, or video file.
    - **Frontend:** I added the processing controls, the job status polling, the Cypress tests, and the one-command start script, and I worked on the bigger UI upgrade (results page, chart, and color tools).
    - **Speed and Direction (Easy goal):** I wrote `SpeedDirectionCalculator` and `SpeedDirectionApp` with tests, had the server run it after every job, and added the SPEED readout next to the video.
    - **Two-Color Tracking (main goal):** I made the server run a two-color job (`startTwoColorJob`) and made the frontend draw each object's path in its own color. I also made the script for the test videos and ran the final check.
    - **Planning:** I wrote `ideas.md` and `goals.md`, split up the work, and made the demo GIF.
- **Nadia:**
   - **Database:** I set up our team's Neon PostgreSQL database and created the jobs table in server/schema.sql. I also connected our server to the database using pg and tested the connection.  
   - **Job Store:** I created the JobStore interface, FakeJobStore for testing, and NeonJobStore to store jobs in our database. I also handled the naming differences between the database and our code and added UUID validation so that an invalid ID returns a 404 instead of a 500 error.
   - **API:** I created the GET /process/{jobId}/status endpoint and wrote 5 tests to make sure it works correctly, including when the database is unavailable.
   - **NeonJobStore Tests (PR #3):** I added tests for creating jobs, marking jobs as completed or failed, and checking how the application handles database errors.
   - **Documentation (PR #5):** I added Javadoc to ImageCentroidTracker and corrected the comment in BinaryGroupFinder to better explain how ties are handled.
   - **Two-Color Tracking (Main Goal):** I created MultiObjectCsvMerger and MultiObjectApp to support tracking two different colors. These combine the CSV files for each color into one CSV file with separate object IDs. I also wrote 9 tests to make sure everything works correctly.

### How we used AI

We used AI tools (Claude Code and GitHub Copilot) throughout the project. Early on, we wrote the core Java classes ourselves and used AI mostly for tests, marking those commits with "AI Used". Later, with our professor's OK, we used it more: to help write code (like the frontend upgrade, the processing speed-up, and the server and frontend parts of our goals), to review our code, and to make test videos. We planned the work, reviewed and tested every change ourselves, and made all the commits. Each of us can explain the parts we worked on.

## License

[MIT](LICENSE)
