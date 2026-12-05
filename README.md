# Centroid Finder

## Overview

Centroid Finder is a full-stack video processing application designed to track the movement of an object based on its color. 
Users can select a video, configure a target color and threshold, preview detection results, and export the object's coordinates over time as a CSV file.

## Application Demo

![Centroid Finder Demo](https://raw.githubusercontent.com/kacastillo/centroid-finder-frontend/main/docs/centroid_demo.gif)

The demonstration showcases the frontend interface and its integration with the Express REST API and Java video processor.

## Repositories

| Repository | Description |
| --- | --- |
| [Centroid Finder](https://github.com/kacastillo/centroid-finder) | Java video processor and Express REST API |
| [Centroid Finder Frontend](https://github.com/kacastillo/centroid-finder-frontend) | React frontend and interactive image processing interface |

## Features

- Color-based object tracking
- Configurable RGB target color and distance threshold
- Image binarization
- Connected-component detection using depth-first search
- Centroid calculation
- Video sampling at one-second intervals
- Video thumbnail generation
- Interactive image processing preview
- Eyedropper color selection
- Asynchronous video processing
- Processing job status tracking
- CSV result generation and download
- Input validation and error handling
- Automated unit and integration tests

## System Architecture

The application consists of three main components: a React frontend, an Express REST API, and a Java video processor.

```mermaid
flowchart TD
    A[React Frontend] <-->|HTTP Requests| B[Express REST API]
    B --> C[FFmpeg Thumbnail Generation]
    B --> D[Java Video Processor]
    D --> E[Color Distance Calculation]
    E --> F[Image Binarization]
    F --> G[Connected Component Detection]
    G --> H[Centroid Calculation]
    H --> I[CSV Output]
    I --> B
    B --> J[Job Status and Results]
    J --> A
```

### React Frontend

Provides an interactive interface for selecting videos, adjusting detection settings, previewing matching pixels, monitoring processing jobs, and downloading results.

### Express Server

Acts as the communication layer between the frontend and Java processor. It validates requests, generates thumbnails, manages processing jobs, and serves generated CSV files.

### Java Video Processor

Performs video decoding, frame sampling, image binarization, connected-component detection, centroid calculation, and CSV generation.

## Technology Stack

| Component | Technologies |
| --- | --- |
| Frontend | React, Vite, Material UI, React Router |
| Backend | Node.js, Express, dotenv |
| Video Processing | Java, JavaCV, FFmpeg |
| Build Tools | Maven, npm |
| Java Testing | JUnit |
| Backend Testing | Jest, Supertest |
| Frontend Testing | Mocha, Cypress |
| Version Control | Git, GitHub |

## Project Structure

```text
centroid-finder/
├── .github/
│   └── workflows/
├── docs/
├── processor/
│   ├── src/
│   │   ├── main/java/
│   │   └── test/java/
│   └── pom.xml
├── server/
│   ├── src/
│   ├── index.js
│   ├── package.json
│   └── postman_collection.json
├── videos/
├── results/
├── jobs/
├── LICENSE
├── README.md
├── plan.md
└── serverPlan.md
```

The `videos`, `results`, and `jobs` directories are used for local application data and may not exist immediately after cloning the repository.

## Prerequisites

Install the following before running the application:

- Java Development Kit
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

Recommended directory structure:

```text
workspace/
├── centroid-finder/
└── centroid-finder-frontend/
```

### 2. Build the Java Processor

```bash
cd centroid-finder/processor
mvn clean package
```

The executable JAR will be available at:

```text
processor/target/videoprocessor.jar
```

Maven compiles the application, resolves dependencies, executes tests, and generates the executable JAR.

### 3. Add Video Files

From the processor directory:

```bash
cd ..
mkdir -p videos
```

Place the videos you want to process inside the `videos` directory.

Supported video extensions include:

- `.mp4`
- `.mov`
- `.avi`
- `.mkv`

Video files must currently be added manually. Uploading videos through the frontend is not supported.

### 4. Start the Express Server

From the backend repository root:

```bash
cd server
npm install
npm run dev
```

Alternatively:

```bash
npm start
```

The backend is available at:

http://localhost:3000

### 5. Start the React Frontend

Open a separate terminal and navigate to the frontend repository:

```bash
cd centroid-finder-frontend
npm install
npm run dev:api
```

Open the application in your browser:

http://localhost:5173/videos

Both the backend and frontend must remain running when using the real API.

## Using the Application

1. Open the frontend in your browser.
2. Select a video from the available videos.
3. Choose a target color using the color picker or eyedropper.
4. Adjust the threshold to improve object detection.
5. Review the binarized image and detected centroid.
6. Submit the video for processing.
7. Wait for the processing job to complete.
8. Download the generated CSV file.

## Video Processing Algorithm

### 1. Frame Sampling

The Java processor extracts frames from the input video at one-second intervals.

### 2. Euclidean Color Distance

Each pixel is compared against the selected RGB target color.

The distance is calculated using:

```text
distance = sqrt(
    (R1 - R2)^2 +
    (G1 - G2)^2 +
    (B1 - B2)^2
)
```

A lower threshold produces stricter color matching, while a higher threshold includes a wider range of colors.

The accepted threshold range is 0 through 442.

### 3. Image Binarization

Pixels whose color distance is strictly below the threshold are classified as matching pixels. All remaining pixels are classified as background.

### 4. Connected Component Detection

Depth-first search (DFS) identifies connected groups of matching pixels.

The largest connected group is selected as the detected object.

### 5. Centroid Calculation

The centroid represents the average position of the pixels belonging to the selected group.

```text
centroidX = sum of x coordinates / number of pixels
centroidY = sum of y coordinates / number of pixels
```

When no matching group exists, the processor records `-1` for both coordinates.

### 6. CSV Generation

The timestamp and centroid coordinates are written to a CSV file for further analysis.

## Command-Line Usage

The Java processor can also run independently without the frontend or Express server.

From the `processor` directory:

```bash
java -jar target/videoprocessor.jar \
  ../videos/ensantina.mp4 \
  output.csv \
  5C0005 \
  80
```

### Command-Line Arguments

| Argument | Description |
| --- | --- |
| `inputPath` | Input video location |
| `outputCsv` | Destination of the CSV file |
| `targetColor` | Six-digit hexadecimal RGB color |
| `threshold` | Integer between 0 and 442 |

The target color may include an optional leading `#`. Quote the value when using it in a shell.

## REST API

Base URL:

```text
http://localhost:3000
```

### Available Endpoints

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | `/api/videos` | Retrieve available videos |
| GET | `/thumbnail/:filename` | Retrieve a JPEG preview |
| POST | `/process/:filename` | Create a processing job |
| GET | `/process/:jobId/status` | Retrieve processing status |
| GET | `/results/:jobId.csv` | Download a generated CSV |

### Retrieve Available Videos

```bash
curl http://localhost:3000/api/videos
```


Each row contains three values:

| Column | Description |
| --- | --- |
| `seconds` | Timestamp in seconds |
| `x` | Horizontal centroid coordinate |
| `y` | Vertical centroid coordinate |

Example output:

```csv
0.000,412,233
1.000,413,233
2.000,-1,-1
3.000,415,235
4.000,417,236
```

The generated CSV does not include a header row.

A coordinate pair of `-1,-1` indicates that no matching object was detected at that timestamp.

## Validation and Error Handling

The backend validates:

- Video filenames and supported extensions
- Video file existence
- Hexadecimal color formatting
- Threshold range and integer formatting
- Missing or repeated query parameters
- Processing job identifiers

Processing failures are recorded and returned through the job status endpoint.

## Current Limitations

- Videos must be manually placed in the server's video directory.
- Detection depends on the selected color and threshold.
- Objects with similar colors may interfere with detection.
- Lighting changes can affect tracking accuracy.
- Only the largest matching connected group is tracked.
- Frames are sampled once per second.
- The frontend preview uses the first frame rather than the entire video.


