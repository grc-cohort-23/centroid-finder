# Centroid Finder

## Overview

Centroid Finder is a full-stack application for tracking the position of objects in videos based on their color.
Users can select a video, choose a target color, adjust the color distance threshold, and customize how frequently the video is sampled. The application provides an interactive preview of the detection settings before processing the entire video.
After processing, users can view color detection statistics and download a CSV containing the object's centroid coordinates over time.
Previously processed results are cached so that the same unchanged video does not need to be processed again when the same settings are used.

## Application Demo

![Centroid Finder Demo](https://raw.githubusercontent.com/kacastillo/centroid-finder-frontend/main/docs/centroid_demo.gif)

The demonstration shows how the React frontend communicates with the Express REST API and Java video processor.

## Repositories

| Repository | Description |
| --- | --- |
| [Centroid Finder](https://github.com/kacastillo/centroid-finder) | Java video processor and Express REST API |
| [Centroid Finder Frontend](https://github.com/kacastillo/centroid-finder-frontend) | React frontend and interactive image processing interface |

## Features

### Video Processing

- Color-based object tracking
- Configurable RGB target color
- Adjustable color distance threshold
- Customizable frame sampling intervals
- Image binarization
- Connected-component detection using depth-first search
- Largest connected group selection
- Centroid calculation
- CSV generation

### Frontend

- Video selection
- Video thumbnail generation
- Interactive image processing preview
- Eyedropper color selection
- Original and binarized frame comparison
- Centroid visualization
- Customizable sampling controls
- Processing progress indicators
- Loading and error messages
- Color detection statistics
- Descriptive CSV download filenames
- Mock development mode

### Backend

- REST API
- Asynchronous video processing
- Processing job status tracking
- Persistent file-based job storage
- SHA-256-based result caching
- Cache invalidation
- Reuse of previously generated CSV results
- Input validation and error handling
- External Java process management
- Automated unit and integration tests

## System Architecture

The application is divided into three main components: the React frontend, the Express REST API, and the Java video processor.

Each component has a separate responsibility, allowing the frontend, backend, and video processing algorithms to be developed and tested independently.

```mermaid
flowchart TD
    A[React Frontend] <-->|HTTP Requests| B[Express REST API]
    B --> C[FFmpeg Thumbnail Generation]
    B --> V[Input Validation]
    V --> K[Generate Cache Key]
    K --> L{Cached Result Exists?}
    L -->|Yes| I[Existing CSV]
    L -->|No| D[Java Video Processor]
    D --> S[Frame Sampling]
    S --> E[Color Distance Calculation]
    E --> F[Image Binarization]
    F --> G[Connected Component Detection]
    G --> H[Centroid Calculation]
    H --> N[Generate CSV]
    N --> I
    B <--> P[Job Metadata Storage]
    I --> T[Color Detection Statistics]
    T --> J[Job Status and Results]
    J --> A
```

### React Frontend

The frontend provides the interface for selecting videos, configuring detection settings, and previewing the selected color.

React components manage the application state, including the target color, threshold, sampling interval, and processing job status.

The frontend communicates with the backend through HTTP requests and periodically checks the processing job until it completes or fails.

Once processing is complete, the frontend displays detection statistics and provides a downloadable CSV.

### Express Server

The Express server connects the frontend to the Java video processor.

Its responsibilities include:

- Listing available videos
- Generating video thumbnails
- Validating processing requests
- Creating and updating processing jobs
- Checking for previously generated results
- Starting the Java processor
- Calculating detection statistics
- Serving generated CSV files
- Returning processing errors

The server uses asynchronous operations so that video processing does not prevent it from handling other requests.

### Java Video Processor

The Java processor handles the computational work required to track objects.

It extracts video frames at the selected sampling interval, compares pixel colors against the target color, binarizes each image, identifies connected groups, and calculates the centroid of the largest matching group.

The results are written to a CSV file.

## Technology Stack

| Component | Technologies |
| --- | --- |
| Frontend | JavaScript, React, Vite, Material UI, React Router |
| Backend | Node.js, Express, dotenv |
| Video Processing | Java, JavaCV, FFmpeg |
| Caching | Node.js Crypto, SHA-256 |
| Storage | JSON and CSV files |
| Build Tools | Maven, npm |
| Java Testing | JUnit |
| Backend Testing | Jest, Supertest |
| Frontend Testing | Mocha, Cypress |
| Code Quality | ESLint |
| Continuous Integration | GitHub Actions |
| Version Control | Git, GitHub |

### Technology Resources

- [Java](https://www.oracle.com/java/)
- [JavaCV](https://github.com/bytedeco/javacv)
- [FFmpeg](https://ffmpeg.org/)
- [Apache Maven](https://maven.apache.org/)
- [Node.js](https://nodejs.org/)
- [Express](https://expressjs.com/)
- [React](https://react.dev/)
- [Vite](https://vite.dev/)
- [Material UI](https://mui.com/)
- [React Router](https://reactrouter.com/)
- [JUnit](https://junit.org/)
- [Jest](https://jestjs.io/)
- [Mocha](https://mochajs.org/)
- [Cypress](https://www.cypress.io/)

## Project Structure

### Backend Repository

```text
centroid-finder/
├── .github/
│   └── workflows/
│       └── run-tests.yml
├── docs/
├── processor/
│   ├── src/
│   │   ├── main/java/
│   │   └── test/java/
│   └── pom.xml
├── server/
│   ├── src/
│   │   ├── app.js
│   │   ├── config.js
│   │   ├── routes.js
│   │   ├── services.js
│   │   ├── resultCache.js
│   │   └── csvStats.js
│   ├── tests/
│   │   ├── csvStats.test.js
│   │   ├── jobStore.test.js
│   │   ├── processorRunner.test.js
│   │   ├── resultCache.test.js
│   │   └── routes.test.js
│   ├── index.js
│   ├── package.json
│   └── postman_collection.json
├── videos/
├── results/
├── jobs/
├── LICENSE
└── README.md
```

### Directory Responsibilities

| Directory | Description |
| --- | --- |
| `processor/` | Java video processing algorithms and tests |
| `server/` | Express API, caching, statistics, and job management |
| `videos/` | Input video files |
| `results/` | Generated CSV results |
| `jobs/` | Processing job metadata and logs |
| `docs/` | Project documentation and images |
| `.github/workflows/` | Automated testing workflows |

The `videos`, `results`, and `jobs` directories contain local application data and may not exist immediately after cloning the repository.

### Important Backend Files

| File | Responsibility |
| --- | --- |
| `app.js` | Configures the Express application |
| `config.js` | Defines application paths and configuration |
| `routes.js` | Defines API endpoints and validates requests |
| `services.js` | Manages processing jobs, Java processes, and thumbnails |
| `resultCache.js` | Generates cache keys and retrieves existing results |
| `csvStats.js` | Calculates color detection statistics |
| `index.js` | Starts the Express server |

### Important Java Files

| File | Responsibility |
| --- | --- |
| `VideoProcessorApp.java` | Java application entry point |
| `ArgumentParser.java` | Validates command-line arguments |
| `VideoProcessorArgs.java` | Stores processing arguments |
| `VideoProcessor.java` | Coordinates video processing |
| `JavaCvFrameSource.java` | Extracts sampled video frames |
| `EuclideanColorDistance.java` | Calculates RGB color distance |
| `DistanceImageBinarizer.java` | Binarizes images |
| `DfsBinaryGroupFinder.java` | Identifies connected pixel groups |
| `CentroidTracker.java` | Tracks the largest matching group |
| `Group.java` | Represents a connected group of pixels |
| `CsvResultWriter.java` | Writes tracking results to CSV |
| `TrackingResult.java` | Represents a tracking result |

## Prerequisites

Install the following software before running the application:

- Java Development Kit 21
- Apache Maven
- Node.js and npm
- FFmpeg
- Git

## Installation and Setup

### 1. Clone the Repositories

```bash
git clone https://github.com/kacastillo/centroid-finder.git
git clone https://github.com/kacastillo/centroid-finder-frontend.git
```

### 2. Build the Java Processor

```bash
cd centroid-finder/processor
mvn clean package
```

Maven downloads dependencies, compiles the Java source code, runs the Java tests, and packages the application into an executable JAR.

The generated JAR is located at:

```text
processor/target/videoprocessor.jar
```

Rebuild the JAR whenever changes are made to the Java processor.

### 3. Add Video Files

From the processor directory:

```bash
cd ..
mkdir -p videos
```

Place the videos you want to process inside the `videos` directory.

Supported video extensions:

- `.mp4`
- `.mov`
- `.avi`
- `.mkv`

Videos must currently be added manually. Uploading videos through the frontend is not supported.

### 4. Start the Express Server

From the backend repository root:

```bash
cd server
npm install
npm start
```

### 5. Start the React Frontend

Open a separate terminal and navigate to the frontend repository.

```bash
cd centroid-finder-frontend
npm install
npm run dev
```

The frontend is available at:

http://localhost:5173/videos

Alternatively, the real API development mode can be started using:

```bash
npm run dev:api
```

Both the frontend and backend must remain running when using the real API.

### Mock Development Mode

The frontend can also run independently using mock data.

```bash
npm run dev:mock
```

Mock mode is useful for developing and testing the frontend without running the Express server or Java processor.

Mock mode does not perform real video processing.

## Using the Application

1. Start the Express backend and React frontend.
2. Open the frontend in a browser.
3. Select a video from the available videos.
4. Choose a target color using the color picker or eyedropper.
5. Adjust the color distance threshold.
6. Select a sampling interval.
7. Review the original and binarized frame previews.
8. Review the detected centroid.
9. Click the process button.
10. Wait for processing to complete or for an existing cached result to be retrieved.
11. Review the color detection statistics.
12. Download the generated CSV.

If the detection settings change after processing, the previous results remain available but are identified as belonging to the earlier settings.

Users can process the video again using the updated settings.

## Video Processing Algorithm

### 1. Frame Sampling

The Java processor extracts frames from the video at configurable intervals.

The default sampling interval is one second, but users can select a different interval to control how frequently the video is examined.

The backend and Java processor accept sampling intervals between 0.1 and 60 seconds.

| Sampling Interval | Expected Samples in a 10-Second Video |
| --- | --- |
| 0.1 seconds | 100 |
| 0.5 seconds | 20 |
| 1 second | 10 |
| 2 seconds | 5 |
| 5 seconds | 2 |

These are expected sample counts assuming the video is exactly ten seconds long and all requested frames can be extracted.

Smaller intervals provide more detailed tracking but require additional processing. Larger intervals reduce processing requirements but may miss movements that occur between samples.

### 2. Euclidean Color Distance

Each pixel is compared with the selected RGB target color.

The application uses Euclidean distance to determine how similar two colors are.

```text
distance = sqrt(
    (R1 - R2)^2 +
    (G1 - G2)^2 +
    (B1 - B2)^2
)
```

Each RGB channel has a value between 0 and 255.

The maximum possible Euclidean distance between two RGB colors is approximately 441.67. Therefore, the application accepts integer threshold values between 0 and 442.

A lower threshold requires a closer color match. A higher threshold allows a wider range of colors to be detected.

### 3. Image Binarization

Binarization converts an image into matching and non-matching pixels.

A pixel is classified as matching when its color distance is strictly less than the selected threshold.

The remaining pixels are classified as background.

The frontend displays matching pixels as white and background pixels as black, allowing users to preview their detection settings before processing the video.

### 4. Connected Component Detection

The application uses depth-first search (DFS) to identify connected groups of matching pixels.

Instead of calculating the average position of every matching pixel in the image, the processor separates matching pixels into connected groups.

The largest connected group is selected as the detected object.

This helps reduce interference from smaller isolated regions, although a larger unrelated region with a similar color may still be selected.

### 5. Centroid Calculation

The centroid represents the average position of the pixels belonging to the selected group.

```text
centroidX = sum of x coordinates / number of pixels

centroidY = sum of y coordinates / number of pixels
```

The resulting X and Y coordinates represent the object's estimated position within the sampled frame.

When no matching group is found, both coordinates are recorded as `-1`.

### 6. CSV Generation

For each sampled frame, the processor writes the timestamp and centroid coordinates to a CSV file.

The generated CSV can be used for movement analysis, visualization, or further processing in spreadsheet and data analysis applications.

## CSV Result Caching

Processing the same video repeatedly can waste computational resources when the video and detection settings have not changed.

To address this, the backend includes a result caching system implemented in `server/src/resultCache.js`.

Before starting a new Java processing job, the server checks whether an identical result already exists.

### Cache Key

The application uses SHA-256 hashing to generate a fingerprint of the video contents.
The video is read in chunks rather than loading the entire video into memory at once.

The cache key includes:

- Cache version
- Original video filename
- SHA-256 hash of the video contents
- Target color
- Color distance threshold
- Sampling interval

The target color and numerical settings are normalized before generating the cache key.

This ensures that equivalent settings produce the same key.

Using the video's contents rather than only its filename also prevents a modified video from incorrectly reusing results generated from an earlier version.

### Cache Lookup

The caching system contains three main functions:

| Function | Description |
| --- | --- |
| `hashVideo()` | Generates a SHA-256 hash of the video contents |
| `createCacheKey()` | Generates a key using the video and processing settings |
| `findCachedResult()` | Searches previously completed jobs for a matching result |

A cached result can be reused when:

- The cache key matches the current request.
- The previous processing job completed successfully.
- The corresponding CSV file still exists.

Failed jobs, unfinished jobs, and missing CSV files are not valid cached results.

### Caching Workflow

```mermaid
flowchart TD
    A[User Processes Video] --> B[Validate Request]
    B --> C[Hash Video Contents]
    C --> D[Generate Cache Key]
    D --> E[Search Previous Jobs]
    E --> F{Valid Cached Result?}
    F -->|Yes| G[Return Existing Job ID]
    F -->|No| H[Create New Processing Job]
    H --> I[Run Java Processor]
    I --> J[Generate CSV]
    J --> K[Update Job Status]
    G --> L[Display Results]
    K --> L
```

### Cache Invalidation

The cache key includes a version number.

When changes are made to the processing algorithm that could affect existing results, the cache version can be increased to prevent incompatible results from being reused.

Increasing the cache version does not automatically delete previously generated CSV files.

## Color Detection Statistics

After a processing job completes, the backend reads the generated CSV and calculates statistics describing how often the selected color was detected.

The statistics are implemented in `server/src/csvStats.js`.

A sampled frame is considered a detection when the tracking result contains valid centroid coordinates.

### Available Statistics

| Statistic | Description |
| --- | --- |
| `totalFrames` | Total number of sampled frames |
| `detectedFrames` | Number of sampled frames containing a detection |
| `secondsBetweenFrames` | Sampling interval determined from the CSV timestamps or fallback interval |
| `secondsDetected` | Estimated duration of color detection |
| `percentDetected` | Percentage of sampled frames containing a detection |

### Detection Percentage

```text
Detection Percentage =
    (Detected Frames / Total Frames) * 100
```

### Estimated Detection Duration

```text
Estimated Detection Duration =
    Detected Frames * Sampling Interval
```

### Example

Consider a ten-second video sampled every 0.5 seconds.

If the processor detects the selected color in 15 out of 20 sampled frames, the results would be:

| Statistic | Value |
| --- | --- |
| Total sampled frames | 20 |
| Detected frames | 15 |
| Frames without detection | 5 |
| Sampling interval | 0.5 seconds |
| Detection percentage | 75% |
| Estimated detection duration | 7.5 seconds |

These values are illustrative examples.

The detection percentage describes how often a matching group was found. It does not measure the accuracy of the tracking algorithm.

The detection duration is an estimate because the application examines sampled frames rather than continuously observing the video.

## Processing History and Result Storage

The application uses persistent file-based storage instead of a database.

Each new processing job is assigned a unique identifier using a UUID.

The identifier associates the job metadata, processing logs, and generated CSV.

### Job Storage

The `jobs` directory stores JSON files containing information about each processing job.

Job metadata includes:

- Original video filename
- Target color
- Threshold
- Sampling interval
- Processing status
- Cache key
- Result location
- Error information when applicable

Example job metadata:

```json
{
  "status": "done",
  "video": "ensantina.mp4",
  "targetColor": "5C0005",
  "threshold": 80,
  "interval": 0.5,
  "cacheKey": "example-cache-key",
  "result": "/results/123e4567-e89b-12d3-a456-426614174000.csv"
}
```

### Result Storage

Generated CSV files are stored in the `results` directory.

```text
jobs/
└── 123e4567-e89b-12d3-a456-426614174000.json

results/
└── 123e4567-e89b-12d3-a456-426614174000.csv
```

The shared UUID makes it possible to associate each CSV with its original video and processing settings.

This storage approach allows the application to reuse completed results after restarting the server, provided the stored files have not been removed.

The application stores processing history, not a record of every individual download.

### Descriptive CSV Downloads

Although the backend uses UUIDs internally, the frontend provides descriptive filenames when downloading CSV results.

The download filename includes the original video name, target color, threshold, and sampling interval.

```text
<video_name>_<color>_threshold<N>_interval<N>s.csv
```

Example:

```text
ensantina_5C0005_threshold80_interval0.5s.csv
```

Processing the same video with identical settings produces the same suggested download filename.

Changing the target color, threshold, or sampling interval produces a different filename.

The filename uses the settings associated with the completed processing job rather than settings that may have been changed afterward.

This makes downloaded results easier to identify without modifying the backend's UUID-based storage or caching system.

Whether duplicate downloads are replaced or renamed depends on the browser's download settings.


### Available Endpoints

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | `/api/videos` | Retrieve available videos |
| GET | `/thumbnail/:filename` | Retrieve a JPEG preview of the first frame |
| POST | `/process/:filename` | Start a processing job or reuse cached results |
| GET | `/process/:jobId/status` | Retrieve processing status and statistics |
| GET | `/results/:jobId.csv` | Retrieve a generated CSV |

## CSV Output

Each CSV row contains three values.

| Column | Description |
| --- | --- |
| `seconds` | Timestamp in seconds |
| `x` | Horizontal centroid coordinate |
| `y` | Vertical centroid coordinate |

Example output using a 0.5-second sampling interval:

```csv
0.000,412,233
0.500,413,233
1.000,-1,-1
1.500,415,235
2.000,417,236
```

The generated CSV does not contain a header row.

A coordinate pair of `-1,-1` indicates that no matching group was detected at that timestamp.

The timestamp interval depends on the sampling settings selected by the user.

### Backend Validation

The Express server validates:

- Video filenames
- Supported video extensions
- Video file existence
- Regular file requirements
- Hexadecimal color formatting
- Integer threshold values
- Threshold range
- Sampling interval formatting
- Sampling interval range
- Missing query parameters
- Repeated query parameters
- Processing job identifiers

Invalid processing requests are rejected before starting Java.

### Java Validation

The Java argument parser independently validates:

- Number of command-line arguments
- Input video location
- Target color formatting
- Threshold values
- Optional sampling interval

Independent validation allows the Java processor to be used safely without requiring the Express server.

### Processing Errors

If the Java processor fails, the backend updates the job status and records the error.

The frontend retrieves the error through the job status endpoint and displays it to the user.

The selected processing settings remain available so the user can correct the problem or try again.

### Cache Error Handling

The caching system avoids reusing:

- Failed processing jobs
- Unfinished processing jobs
- Invalid job metadata
- Missing CSV files
- Results generated with different settings

## Testing

Testing is divided across the Java processor, Express backend, and React frontend.

The project uses automated tests to verify individual algorithms, processing behavior, API endpoints, and user workflows.

### Java Tests

The Java processor uses JUnit.

From the `processor` directory:

```bash
mvn test
```

Java tests cover areas including:

- Command-line argument validation
- Euclidean color distance
- Image binarization
- Connected-component detection
- Centroid calculation
- Video frame sampling
- CSV result formatting
- Video processing behavior

The Java processor uses interfaces such as `FrameSource` and `ResultWriter` to separate the processing logic from specific implementations.

This allows components to be tested independently.


### Color-Based Tracking

The application relies on color similarity rather than intelligent object recognition.

Shadows, changes in lighting, and unrelated objects with similar colors can affect detection.

This helped demonstrate the difference between detecting a matching color and accurately identifying a specific object throughout a video.

## Current Limitations

- Videos must be manually placed in the server's video directory.
- The frontend previews the first frame rather than playing the entire video.
- Detection depends on the selected color and threshold.
- Similar-colored objects may interfere with detection.
- Lighting changes and shadows can affect tracking.
- Only the largest matching connected group is tracked.
- The processor does not maintain object identity between frames.
- Movement between sampled frames may be missed.
- Detection percentage does not represent tracking accuracy.
- Detection duration is an estimate based on sampled frames.
- Hashing large video files introduces additional overhead.
- Simultaneous identical requests may create duplicate processing jobs.
- File-based job storage may become inefficient as the number of jobs increases.
- There is no dedicated searchable processing history interface.
- Browser settings determine how duplicate CSV downloads are handled.

## Future Improvements

Possible future improvements include:

- Video uploads through the frontend
- Interactive video playback
- Selecting a region of interest using the mouse
- Tracking multiple target colors
- Tracking multiple objects simultaneously
- Detecting unrealistic centroid movements
- Improving tracking under changing lighting conditions
- Adding a searchable processing history interface
- Adding cache management and cleanup
- Using a database for larger-scale job storage
- Visualizing centroid movement over time
- Deploying the application for remote access

These features are potential improvements rather than currently implemented functionality.

## Project Summary

Centroid Finder combines Java video processing with a JavaScript-based web application.

The project demonstrates how image processing algorithms can be integrated into a full-stack application through a REST API.

The final improvements include customizable sampling, persistent processing jobs, CSV result caching, color detection statistics, improved testing, error handling, and descriptive CSV downloads.

The project also provided experience with software architecture, debugging, performance optimization, automated testing, documentation, and collaborative development.
