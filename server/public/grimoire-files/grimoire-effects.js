export const spells = [
  {
    title: "Astral Ember", attribute: "Starfire", rank: "A",
    trait: "Piercing heat", color: "#ffd087", cover: "#502615", sigil: "star",
    incantation: ["Falling stars,", "lend me your fire."],
  },
  {
    title: "Lunar Veil", attribute: "Moonlight", rank: "A",
    trait: "Illusion ward", color: "#d8c3ff", cover: "#262039", sigil: "moon",
    incantation: ["Silver moon,", "open the hidden gate."],
  },
  {
    title: "Verdant Crown", attribute: "Wildwood", rank: "B",
    trait: "Restoring field", color: "#a6f0a1", cover: "#213325", sigil: "leaf",
    incantation: ["Roots below,", "shelter those above."],
  },
  {
    title: "Tempest Codex", attribute: "Storm", rank: "S",
    trait: "Chain lightning", color: "#9ee9ff", cover: "#182d49", sigil: "bolt",
    incantation: ["Sky of iron,", "answer with thunder."],
  },
  {
    title: "Glacier Archive", attribute: "Frost", rank: "B",
    trait: "Frozen barrier", color: "#bbf6ff", cover: "#243749", sigil: "crystal",
    incantation: ["Winter,", "seal this place in glass."],
  },
  {
    title: "Obsidian Oath", attribute: "Shadow", rank: "S",
    trait: "Binding field", color: "#ffa5dc", cover: "#361527", sigil: "diamond",
    incantation: ["Silent shadow,", "bind what I mark."],
  },
];

const fingers = [[8, 6], [12, 10], [16, 14], [20, 18]];
const deck = [];

function nextSpell() {
  if (deck.length === 0) deck.push(...spells);
  const index = Math.floor(Math.random() * deck.length);
  return deck.splice(index, 1)[0];
}

function isOpenPalm(hand, width, height) {
  function distance(a, b) {
    return Math.hypot(
      (hand[a].x - hand[b].x) * width,
      (hand[a].y - hand[b].y) * height
    );
  }

  const palm = distance(0, 9);
  return palm >= 8 && fingers.every(([tip, joint]) =>
    distance(0, tip) > distance(0, joint) + palm * 0.14
  );
}

export class GrimoireGestures {
  hands = new Map();

  update(hands, labels, width, height, now) {
    hands.forEach((hand, index) => {
      const label = labels[index];
      const uniqueLabel = label && labels.indexOf(label) === labels.lastIndexOf(label);
      const key = uniqueLabel ? label : index;

      let state = this.hands.get(key);
      if (!state) {
        state = { openSince: null, book: null, spell: null, seenAt: now };
        this.hands.set(key, state);
      }

      state.seenAt = now;

      if (!isOpenPalm(hand, width, height)) {
        state.openSince = null;
        state.book = null;
        return;
      }

      state.openSince ??= now;
      const x = (hand[0].x + hand[5].x + hand[17].x) * width / 3;
      const y = (hand[0].y + hand[5].y + hand[17].y) * height / 3;

      if (!state.book && now - state.openSince >= 260) {
        state.spell ??= nextSpell();
        state.book = { spell: state.spell, openedAt: now, x, y };
      }

      if (state.book) {
        state.book.x += (x - state.book.x) * 0.65;
        state.book.y += (y - state.book.y) * 0.65;
      }
    });

    for (const state of this.hands.values()) {
      if (now - state.seenAt > 160) {
        state.openSince = null;
        state.book = null;
      }
    }

    return Array.from(this.hands.values()).flatMap(
      state => state.book ? [state.book] : []
    );
  }
}