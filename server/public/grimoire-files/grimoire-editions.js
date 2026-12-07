const titles = [
  "Astral Ember", "Lunar Veil", "Verdant Crown", "Tempest Codex",
  "Glacier Archive", "Obsidian Oath", "Tidal Atlas", "Dune Testament",
  "Aurora Scripture", "Ironbound Grimoire",
];

const covers = new Map(titles.map((title) => {
  const image = new Image();
  const filename = title.toLowerCase().replaceAll(" ", "-");
  image.src = new URL(`./grimoire-covers/${filename}.png`, import.meta.url).href;
  return [title, image];
}));

export const extraSpells = [
  {
    title: "Tidal Atlas", attribute: "Tide", rank: "A",
    trait: "Rising wave", color: "#8ff6ed", cover: "#10424c", sigil: "moon",
    incantation: ["Ocean deep,", "carry my voice."],
  },
  {
    title: "Dune Testament", attribute: "Sand", rank: "B",
    trait: "Shifting dunes", color: "#ffe3a3", cover: "#654025", sigil: "star",
    incantation: ["Golden dust,", "rise around me."],
  },
  {
    title: "Aurora Scripture", attribute: "Aurora", rank: "S",
    trait: "Prismatic light", color: "#c4b5ff", cover: "#43316f", sigil: "crystal",
    incantation: ["Lights of the north,", "unfold the sky."],
  },
  {
    title: "Ironbound Grimoire", attribute: "Iron", rank: "A",
    trait: "Steel bulwark", color: "#cbd8ea", cover: "#303c4a", sigil: "diamond",
    incantation: ["Iron below,", "answer my call."],
  },
];

export function drawEditionCover(ctx, book, size, now) {
    const cover = covers.get(book.spell.title);
    const elapsed = now - book.openedAt;
    const closed = book.closed === true;
  
    if (!cover?.naturalWidth || (!closed && (elapsed < 0 || elapsed >= 700))) {
      return false;
    }
  
    const height = size * 0.98;
    const width = height * cover.naturalWidth / cover.naturalHeight;
    const x = Math.max(width / 2, Math.min(ctx.canvas.width - width / 2, book.x));
    const bob = closed ? Math.sin(now / 500) * size * 0.025 : 0;
    const y = Math.max(
      height / 2,
      Math.min(ctx.canvas.height - height / 2, book.y - size * 0.48 + bob)
    );
  
    ctx.save();
    ctx.globalAlpha = closed
      ? (book.coverOpacity ?? 1)
      : Math.min(1, elapsed / 100, (700 - elapsed) / 130);
    ctx.shadowColor = "#0a0615";
    ctx.shadowBlur = size * 0.1;
    ctx.shadowOffsetY = size * 0.025;
    ctx.drawImage(cover, x - width / 2, y - height / 2, width, height);
    ctx.restore();
  
    return closed || elapsed < 570;
  }