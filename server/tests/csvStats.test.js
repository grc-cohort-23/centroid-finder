/**
 * Tests for src/csvStats.js: counting how often the color was detected.
 */
const { calculateDetectionStats } = require("../src/csvStats");

describe("calculateDetectionStats", () => {
  test("a mix of detected and not detected", () => {
    const csv = "0.000,10,20\n1.000,-1,-1\n2.000,12,22\n";

    expect(calculateDetectionStats(csv)).toEqual({
      totalFrames: 3,
      detectedFrames: 2,
      secondsBetweenFrames: 1,
      secondsDetected: 2,
      percentDetected: 66.7,
    });
  });

  test("never detected gives 0%", () => {
    const csv = "0.000,-1,-1\n1.000,-1,-1\n";

    expect(calculateDetectionStats(csv).percentDetected).toBe(0);
  });

  test("measures the interval from the timestamps", () => {
    const csv = "0.000,10,20\n0.500,11,21\n1.000,12,22\n";

    expect(calculateDetectionStats(csv).secondsBetweenFrames).toBe(0.5);
  });

  test("an empty CSV gives 0% instead of dividing by zero", () => {
    expect(calculateDetectionStats("").percentDetected).toBe(0);
  });

  test("skips broken lines", () => {
    const csv = "0.000,10,20\nnot,a,row\n1.000,11\n";

    expect(calculateDetectionStats(csv).totalFrames).toBe(1);
  });
});