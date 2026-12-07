const express = require("express");
const path = require("node:path");

const projectRoot = path.resolve(__dirname, "..");

require("dotenv").config({
  path: path.join(projectRoot, ".env"),
});

const app = express();
const port = process.env.PORT || 3000;
app.use("/grimoire", express.static(path.join(__dirname, "public")));

app.use(require("./processingRoutes"));
app.use(require("./videoRoutes"));

app.post("/grimoire/check-target", express.json(), (req, res) => {
  const points = req.body?.points;

  if (!Array.isArray(points)) {
    return res.status(400).json({ error: "Expected an array of points." });
  }

  const hit = points.some(
    (point) =>
      Number.isFinite(point?.x) &&
      Number.isFinite(point?.y) &&
      Math.hypot(point.x - 0.5, point.y - 0.5) <= 0.06
  );

  res.json({ hit });
});
if (require.main === module) {
  app.listen(port, () => {
    console.log(`Server listening on http://localhost:${port}`);
  });
}

module.exports = app;
