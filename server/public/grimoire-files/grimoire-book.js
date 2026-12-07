const pagesCache = new WeakMap();

function writeText(ctx, value, x, y, size, italic = false) {
  ctx.fillStyle = "#492e2c";
  ctx.font = `${italic ? "italic " : ""}${size}px Georgia, serif`;
  ctx.textAlign = "center";
  ctx.fillText(value, x, y, 142);
}

function pagePath(ctx, side, offset = 0) {
  ctx.beginPath();
  ctx.moveTo(0, -84 + offset);
  ctx.bezierCurveTo(
    side * 45, -105 + offset,
    side * 118, -101 + offset,
    side * 162, -87 + offset
  );
  ctx.quadraticCurveTo(side * 169, 0, side * 162, 78 + offset);
  ctx.bezierCurveTo(
    side * 115, 64 + offset,
    side * 55, 70 + offset,
    0, 91 + offset
  );
  ctx.closePath();
}

function drawSigil(ctx, x, y, shape, color) {
  ctx.save();
  ctx.translate(x, y);
  ctx.strokeStyle = color;
  ctx.lineWidth = 1.4;

  ctx.beginPath();
  ctx.arc(0, 0, 24, 0, Math.PI * 2);
  ctx.stroke();
  ctx.beginPath();

  if (shape === "moon") {
    ctx.arc(0, 0, 17, 0.7, Math.PI * 2 - 0.7);
    ctx.quadraticCurveTo(-10, 0, 13, 11);
  } else if (shape === "leaf") {
    ctx.moveTo(-13, 12);
    ctx.quadraticCurveTo(-15, -16, 15, -15);
    ctx.quadraticCurveTo(16, 14, -13, 12);
    ctx.lineTo(15, -15);
  } else if (shape === "bolt") {
    ctx.moveTo(5, -18);
    ctx.lineTo(-11, 3);
    ctx.lineTo(0, 3);
    ctx.lineTo(-5, 18);
    ctx.lineTo(13, -3);
    ctx.lineTo(2, -3);
  } else {
    const corners = shape === "star" ? 10 : shape === "crystal" ? 6 : 4;
    for (let i = 0; i < corners; i++) {
      const angle = i * Math.PI * 2 / corners - Math.PI / 2;
      const radius = shape === "star" && i % 2 === 1 ? 8 : 18;
      const px = Math.cos(angle) * radius;
      const py = Math.sin(angle) * radius;

      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
  }

  ctx.closePath();
  ctx.stroke();
  ctx.restore();
}

function makePages(spell, page) {
  const canvas = document.createElement("canvas");
  canvas.width = 368;
  canvas.height = 224;

  const ctx = canvas.getContext("2d");
  ctx.translate(184, 107);

  for (const side of [-1, 1]) {
    ctx.save();
    ctx.scale(1.04, 1.04);
    pagePath(ctx, side, 7);
    ctx.fillStyle = spell.cover;
    ctx.strokeStyle = spell.color;
    ctx.lineWidth = 2;
    ctx.fill();
    ctx.stroke();
    ctx.restore();

    const paper = ctx.createLinearGradient(0, 0, side * 162, 0);
    paper.addColorStop(0, "#97734d");
    paper.addColorStop(0.24, "#e7cea0");
    paper.addColorStop(0.60, "#fff0cc");
    paper.addColorStop(1, "#c8a675");

    for (let layer = 5; layer >= 0; layer--) {
      pagePath(ctx, side, layer * 2);
      ctx.fillStyle = layer === 0 ? paper : "#c2a17a";
      ctx.strokeStyle = "#8d6a48";
      ctx.lineWidth = 0.6;
      ctx.fill();
      ctx.stroke();
    }

    ctx.save();
    ctx.clip();
    ctx.fillStyle = "#6f4b2720";

    for (let i = 0; i < 100; i++) {
      const x = side * ((i * 53) % 163);
      const y = -100 + ((i * 67) % 200);
      ctx.fillRect(x, y, 2, 1);
    }

    ctx.restore();
  }

  const spellsByBook = {
    "Astral Ember": [
      ["Star Spark", "Wake the sleeping embers.", "A trail of golden sparks."],
      ["Ember Ring", "Circle me in living flame.", "A ring of fire spreads outward."],
      ["Meteor Rain", "Let the heavens fall in fire.", "Glowing embers rain down."],
    ],
    "Lunar Veil": [
      ["Moon Lantern", "Silver light, show me the way.", "Small lights orbit your palm."],
      ["Mist Veil", "Let the night cover my steps.", "A ribbon of mist uncurls."],
      ["Crescent Ward", "Moon above, shelter me.", "A silver crescent forms a shield."],
    ],
    "Verdant Crown": [
      ["Seed of Light", "Little seed, wake and grow.", "Green motes rise from your palm."],
      ["Bramble Circle", "Roots below, stand with me.", "A ring of vines grows outward."],
      ["Petal Gale", "Let the petals take the wind.", "Petals spiral through the air."],
    ],
    "Tempest Codex": [
      ["Static Thread", "Small storm, gather here.", "Blue sparks jump between points."],
      ["Forked Bolt", "Sky of iron, answer me.", "A bolt splits into three."],
      ["Thunder Ring", "Thunder, roll beyond my hand.", "A bright shockwave expands."],
    ],
    "Glacier Archive": [
      ["Frost Bloom", "Winter, breathe upon my hand.", "Ice crystals bloom in place."],
      ["Glass Shards", "Cold light, break into stars.", "Ice shards scatter outward."],
      ["Winter Halo", "Hold the cold in a circle.", "Snow orbits in a pale ring."],
    ],
    "Obsidian Oath": [
      ["Shadow Trace", "Follow my hand, silent shade.", "A dark ribbon trails your palm."],
      ["Night Bind", "Tie the dark into a knot.", "Violet threads gather inward."],
      ["Eclipse Seal", "Let the last light fade.", "A dark seal opens with a violet rim."],
    ],
  };

  const chapter = spellsByBook[spell.title]?.[page];
  const [spellName, words, description] = chapter ?? [
    spell.attribute,
    spell.incantation.join(" "),
    spell.trait,
  ];

  writeText(ctx, `SPELL ${page + 1}`, -82, -58, 10);
  writeText(ctx, spellName, -82, -29, 17, true);
  writeText(ctx, words, -82, 1, 12, true);
  writeText(ctx, "EFFECT", -82, 29, 9);
  writeText(ctx, description, -82, 49, 11);

  writeText(ctx, spell.title, 82, -56, 19, true);
  drawSigil(ctx, 82, -19, spell.sigil, "#492e2c");
  writeText(ctx, spell.attribute, 82, 32, 14);
  writeText(ctx, `Spell Rank ${spell.rank}`, 82, 56, 13);

  return canvas;
}

function drawMagic(ctx, book, size, now) {
  const { spell, openedAt, x, y } = book;
  const radius = size * 0.38;
  const pulse = Math.min(1, (now - openedAt) / 670);

  ctx.save();
  ctx.strokeStyle = spell.color;
  ctx.fillStyle = spell.color;
  ctx.globalAlpha = 0.78;
  ctx.lineWidth = 1.6;

  ctx.beginPath();
  ctx.ellipse(x, y, radius, radius * 0.28, 0, 0, Math.PI * 2);
  ctx.stroke();

  if (pulse < 1) {
    ctx.globalAlpha = (1 - pulse) * 0.75;
    ctx.beginPath();
    ctx.ellipse(
      x, y,
      radius * (1 + pulse * 2),
      radius * (0.28 + pulse * 0.85),
      0, 0, Math.PI * 2
    );
    ctx.stroke();
  }

  for (let i = 0; i < 14; i++) {
    const angle = i * 2.399 + now / 720;
    const rise = ((now / 960 + i * 0.09) % 1) * size * 0.75;
    const px = x + Math.cos(angle) * radius;
    const py = y + Math.sin(angle) * radius * 0.25 - rise;
    const spark = 1.5 + i % 3;

    ctx.globalAlpha = 0.38 + 0.44 * Math.sin(angle) ** 2;
    ctx.beginPath();

    if (spell.sigil === "bolt") {
      ctx.moveTo(px + spark, py - spark * 2);
      ctx.lineTo(px - spark, py);
      ctx.lineTo(px + spark, py);
      ctx.lineTo(px - spark, py + spark * 2);
      ctx.stroke();
    } else if (spell.sigil === "leaf" || spell.sigil === "moon") {
      ctx.ellipse(px, py, spark, spark * 0.5, angle, 0, Math.PI * 2);
      ctx.fill();
    } else {
      ctx.moveTo(px, py - spark * 1.7);
      ctx.lineTo(px + spark, py);
      ctx.lineTo(px, py + spark * 1.7);
      ctx.lineTo(px - spark, py);
      ctx.closePath();
      ctx.fill();
    }
  }

  ctx.restore();
}

export function drawPalmGrimoire(ctx, book, size, now) {
  if (size <= 0) return;

  const { spell, openedAt, x, y } = book;
  const page = book.page ?? 0;
  const previousPage = book.previousPage ?? page;

  let cachedPages = pagesCache.get(spell);
  if (!cachedPages) {
    cachedPages = [];
    pagesCache.set(spell, cachedPages);
  }

  cachedPages[page] ??= makePages(spell, page);

  const progress = Math.max(0, Math.min(1, (now - openedAt) / 440));
  const ease = 1 - (1 - progress) ** 3;
  const fullWidth = size * 1.36;
  const width = fullWidth * (0.18 + ease * 0.82);
  const height = fullWidth * (224 / 368) * (0.54 + ease * 0.46);

  const left = Math.max(0, Math.min(ctx.canvas.width - width, x - width / 2));
  const centerX = left + width / 2;
  const bottom = y - 6 - ease * 18 + Math.sin(now / 520) * 2 * ease;
  const top = Math.max(0, Math.min(ctx.canvas.height - height, bottom - height));

  drawMagic(ctx, book, size, now);

  ctx.save();
  ctx.globalAlpha = 0.35 + ease * 0.65;
  ctx.drawImage(cachedPages[page], left, top, width, height);

  const elapsed = now - (book.flippedAt ?? -Infinity);

  if (elapsed >= 0 && elapsed < 380 && previousPage !== page) {
    cachedPages[previousPage] ??= makePages(spell, previousPage);

    const oldPages = cachedPages[previousPage];
    const forward = page > previousPage;
    const half = oldPages.width / 2;
    const turnedWidth = (width / 2) * Math.cos((elapsed / 380) * Math.PI / 2);
    const turnedLeft = forward ? centerX : centerX - turnedWidth;

    ctx.drawImage(
      oldPages,
      forward ? half : 0, 0, half, oldPages.height,
      turnedLeft, top, turnedWidth, height
    );
  }

  ctx.restore();
}