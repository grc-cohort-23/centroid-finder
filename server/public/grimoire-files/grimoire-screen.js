const lastPageByBook = new WeakMap();

export function showScreenSpell(book, overlay) {
  const page = book.page ?? 0;
  if (lastPageByBook.get(book) === page) return;

  const bounds = overlay.getBoundingClientRect();
  if (!overlay.width || !overlay.height || !bounds.width || !bounds.height) return;

  lastPageByBook.set(book, page);

  const spell = book.spell;
  const color = spell?.pages?.[page]?.color ?? spell?.color ?? "#c084fc";
  const palette = [color, "#fff4c2", "#e9c3ff"];
  const reach = Math.min(window.innerWidth, window.innerHeight) * 0.6;
  const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  const burst = document.createElement("div");
  burst.setAttribute("aria-hidden", "true");
  Object.assign(burst.style, {
    position: "fixed",
    left: `${bounds.left + (book.x / overlay.width) * bounds.width}px`,
    top: `${bounds.top + (book.y / overlay.height) * bounds.height}px`,
    zIndex: "999",
    pointerEvents: "none",
  });

  const ring = document.createElement("div");
  Object.assign(ring.style, {
    position: "absolute",
    left: "-34px",
    top: "-34px",
    width: "68px",
    height: "68px",
    borderRadius: "50%",
    border: `2px solid ${color}`,
    boxShadow: `0 0 18px ${color}, inset 0 0 15px ${color}`,
  });

  burst.append(ring);
  document.body.append(burst);

  const wave = ring.animate(
    [
      { transform: "scale(0.35)", opacity: 0.9 },
      { transform: `scale(${reducedMotion ? 1 : 1 + reach / 34})`, opacity: 0 },
    ],
    { duration: 760, easing: "ease-out", fill: "forwards" }
  );

  if (!reducedMotion) {
    for (let i = 0; i < 24; i++) {
      const spark = document.createElement("span");
      const angle = i * Math.PI * 2 / 24;
      const distance = reach * (0.4 + Math.random() * 0.6);
      const ink = palette[i % palette.length];

      Object.assign(spark.style, {
        position: "absolute",
        width: "12px",
        height: "3px",
        borderRadius: "50%",
        background: ink,
        boxShadow: `0 0 10px ${ink}`,
      });

      burst.append(spark);
      spark.animate(
        [
          { transform: `rotate(${angle}rad)`, opacity: 1 },
          {
            transform: `rotate(${angle}rad) translateX(${distance}px) scale(0.25)`,
            opacity: 0,
          },
        ],
        { duration: 480 + Math.random() * 220, easing: "ease-out", fill: "forwards" }
      );
    }
  }

  wave.onfinish = () => burst.remove();
}