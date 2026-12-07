import { extraSpells } from "./grimoire-editions.js";
const spells = [
  {
    title: "Astral Ember",
    attribute: "Starfire",
    rank: "A",
    trait: "Piercing heat",
    color: "#ffd087",
    cover: "#502615",
    sigil: "star",
    incantation: ["Falling stars,", "lend me your fire."],
  },
  {
    title: "Lunar Veil",
    attribute: "Moonlight",
    rank: "A",
    trait: "Illusion ward",
    color: "#d8c3ff",
    cover: "#262039",
    sigil: "moon",
    incantation: ["Silver moon,", "open the hidden gate."],
  },
  {
    title: "Verdant Crown",
    attribute: "Wildwood",
    rank: "B",
    trait: "Restoring field",
    color: "#a6f0a1",
    cover: "#213325",
    sigil: "leaf",
    incantation: ["Roots below,", "shelter those above."],
  },
  {
    title: "Tempest Codex",
    attribute: "Storm",
    rank: "S",
    trait: "Chain lightning",
    color: "#9ee9ff",
    cover: "#182d49",
    sigil: "bolt",
    incantation: ["Sky of iron,", "answer with thunder."],
  },
  {
    title: "Glacier Archive",
    attribute: "Frost",
    rank: "B",
    trait: "Frozen barrier",
    color: "#bbf6ff",
    cover: "#243749",
    sigil: "crystal",
    incantation: ["Winter,", "seal this place in glass."],
  },
  {
    title: "Obsidian Oath",
    attribute: "Shadow",
    rank: "S",
    trait: "Binding field",
    color: "#ffa5dc",
    cover: "#361527",
    sigil: "diamond",
    incantation: ["Silent shadow,", "bind what I mark."],
  },
  ...extraSpells,

];



const fingers = [
  [5, 6, 8],
  [9, 10, 12],
  [13, 14, 16],
  [17, 18, 20],
];

const deck = [];
const OPEN_HOLD_MS = 160;
const TRACKING_GRACE_MS = 220;

// hands swipes :)
const PAGE_COUNT = 3;
const SWIPE_WINDOW_MS = 950;
const FLIP_COOLDOWN_MS = 550;

function updatePageSwipe(book, x, y, width, height, now) {
  if (book.swipeAnchor !== book.swipeStart) {
    book.swipeAnchor = book.swipeStart;
    book.swipeSamples = [book.swipeStart];
  }

  if (now - book.flippedAt < FLIP_COOLDOWN_MS) {
    book.swipeSamples = [];
    return;
  }

  const samples = book.swipeSamples.filter(
    (point) => now - point.time <= SWIPE_WINDOW_MS
  );

  const start = samples.find(
    (point) =>
      Math.abs(x - point.x) >= width * 0.08 &&
      Math.abs(y - point.y) <= height * 0.16
  );

  samples.push({ x, y, time: now });
  book.swipeSamples = samples;

  if (!start) return;

  book.swipeSamples = [];
  const direction = x > start.x ? 1 : -1;
  const nextPage = Math.max(0, Math.min(PAGE_COUNT - 1, book.page + direction));

  if (nextPage === book.page) return;

  book.previousPage = book.page;
  book.page = nextPage;
  book.flippedAt = now;
}
function drawSpell() {
  if (deck.length === 0) deck.push(...spells);
  return deck.splice(Math.floor(Math.random() * deck.length), 1)[0];
}

function countExtendedFingers(hand, width, height) {
  function distance(a, b) {
    return Math.hypot(
      (hand[a].x - hand[b].x) * width,
      (hand[a].y - hand[b].y) * height
    );
  }

  const palmLength = distance(0, 9);
  if (palmLength < 5) return 0;

  return fingers.filter(
    ([base, joint, tip]) =>
      distance(0, tip) > distance(0, joint) + palmLength * 0.04 &&
      distance(base, tip) > distance(base, joint) * 1.2
  ).length;
}

export class GrimoireGestures {
  hands = new Map();
  openHands = 0;
  holderKey = null;
  swipeHandKey = null;

  update(hands, labels, width, height, now) {
    this.openHands = 0;
    const visibleHands = new Map();

    hands.forEach((hand, index) => {
      const label = labels[index];
      const uniqueLabel =
        label && labels.indexOf(label) === labels.lastIndexOf(label);
      const key = uniqueLabel ? label : index;
      const x = ((hand[0].x + hand[5].x + hand[17].x) * width) / 3;
      const y = ((hand[0].y + hand[5].y + hand[17].y) * height) / 3;
      const extendedFingers = countExtendedFingers(hand, width, height);
      const open = extendedFingers >= 3;
      const palmSize = Math.hypot(
        (hand[0].x - hand[9].x) * width,
        (hand[0].y - hand[9].y) * height
      );
      const pinchGap = Math.hypot(
        (hand[4].x - hand[8].x) * width,
        (hand[4].y - hand[8].y) * height
      );

      visibleHands.set(key, {
        x,
        y,
        extendedFingers,
        pinchRatio: palmSize >= 5 ? pinchGap / palmSize : Infinity,
        tip: { x: hand[8].x * width, y: hand[8].y * height },
        tilt:
          Math.abs((hand[12].x - hand[0].x) * width) /
          Math.max(
            1,
            Math.hypot(
              (hand[12].x - hand[0].x) * width,
              (hand[12].y - hand[0].y) * height
            )
          ),
      });

      let state = this.hands.get(key);
      if (!state) {
        state = {
          openSince: null,
          lastOpen: -Infinity,
          spell: null,
          book: null,
        };
        this.hands.set(key, state);
      }

      if (!open) {
        state.openSince = null;
        return;
      }

      this.openHands += 1;
      state.openSince ??= now;
      state.lastOpen = now;
    });

    for (const [key, state] of this.hands) {
      if (!visibleHands.has(key)) state.openSince = null;
    }

    // Keep the first hand as the holder until it closes or leaves view.
    

    if (this.holderKey !== null) {
      const holder = this.hands.get(this.holderKey);
      const position = visibleHands.get(this.holderKey);

      if (position) {
        holder.book.missingSince = null;
        holder.book.coverOpacity = 1;
        if (position.extendedFingers <= 1) {
          holder.book.closed = true;
        } else if (position.extendedFingers >= 3) {
          holder.book.closed = false;
        }
      } else {
        holder.book.missingSince ??= now;
        const missingFor = now - holder.book.missingSince;

        holder.book.closed = true;
        holder.book.coverOpacity = Math.max(
          0,
          1 - Math.max(0, missingFor - 300) / 600
        );

        if (holder.book.coverOpacity === 0) {
          holder.book = null;
          this.holderKey = null;
          this.swipeHandKey = null;
        }
      }
    }

    if (this.holderKey === null) {
      for (const [key, position] of visibleHands) {
        const state = this.hands.get(key);
        if (state.openSince === null || now - state.openSince < OPEN_HOLD_MS) {
          continue;
        }

        state.spell ??= drawSpell();
        state.book = {
          spell: state.spell,
          openedAt: now,
          x: position.x,
          y: position.y,
          page: 0,
          previousPage: 0,
          flippedAt: -Infinity,
          swipeStart: null,
        };

        this.holderKey = key;
        break;
      }
    }

    if (this.holderKey === null) return [];

    const book = this.hands.get(this.holderKey).book;
    const holderPosition = visibleHands.get(this.holderKey);

    const holderState = this.hands.get(this.holderKey);

    if (
      holderPosition &&
      holderState.openSince !== null &&
      now - holderState.openSince >= 450 &&
      !book.palmSpellCast
    ) {
      book.palmSpellCast = true;
      book.castAt = now;
    }

    if (holderPosition) {
      book.x += (holderPosition.x - book.x) * 0.68;
      book.y += (holderPosition.y - book.y) * 0.68;
    }

    // Only the other hand can turn pages.
    const swipeHand = holderPosition
      ? Array.from(visibleHands.entries()).find(
          ([key]) => key !== this.holderKey
        )
      : undefined;
      if (book.closed || !swipeHand) {
      this.swipeHandKey = null;
      book.swipeSamples = [];
      book.swipePosition = null;
      book.magicTip = null;
      return [book];
    }

    const [key, position] = swipeHand;
    const tip = position.tip;

    if (this.swipeHandKey !== key) {
      this.swipeHandKey = key;
      book.swipeSamples = [];
    }

    book.swipePosition = tip;
    book.magicTip = tip;

    if (now - book.flippedAt < FLIP_COOLDOWN_MS) {
      return [book];
    }

    const samples = (book.swipeSamples ?? []).filter(
      (point) => now - point.time <= 600
    );

    const movedSideways = samples.some((point) => {
      const dx = Math.abs(tip.x - point.x);
      const dy = Math.abs(tip.y - point.y);
      return dx >= width * 0.025 && dx >= dy * 0.6;
    });

    if (movedSideways) {
      book.previousPage = book.page;
      book.page = (book.page + 1) % PAGE_COUNT;
      book.flippedAt = now;
      book.castAt = now;
      book.swipeSamples = [];
    } else {
      samples.push({ ...tip, time: now });
      book.swipeSamples = samples;
    }

    return [book];
  }
}
