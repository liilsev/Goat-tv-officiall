// Makes a page's plain white or dark surfaces see-through over a soft themed backdrop,
// like the browser's own glass. Pictures, video and coloured buttons are left alone.
(() => {
  if (window.top !== window) return;

  const STYLE_ID = 'goat-site-glass';
  const MARK = 'data-goat-glass';
  const SKIP = 'img,video,canvas,svg,iframe,picture,input,textarea,select,.html5-video-player';
  // How see-through each style is: surface opacity and blur.
  const STYLES = {
    CLEAR: { fill: 0.42, blur: 22 },
    FROSTED: { fill: 0.62, blur: 40 },
    TINTED: { fill: 0.50, blur: 24 },
    LIQUID: { fill: 0.28, blur: 14 },
  };

  let config = null;
  let observer = null;
  let pending = null;

  const parse = (color) => {
    const m = /rgba?\(([\d.]+),\s*([\d.]+),\s*([\d.]+)(?:,\s*([\d.]+))?\)/.exec(color);
    return m ? { r: +m[1], g: +m[2], b: +m[3], a: m[4] === undefined ? 1 : +m[4] } : null;
  };

  // Only nearly grey, very light or very dark backgrounds are page surfaces.
  const surfaceTone = (c) => {
    if (!c || c.a < 0.9) return null;
    const max = Math.max(c.r, c.g, c.b);
    const min = Math.min(c.r, c.g, c.b);
    if (max - min > 30) return null;
    if (min >= 222) return 'light';
    if (max <= 62) return 'dark';
    return null;
  };

  const dark = () => matchMedia('(prefers-color-scheme: dark)').matches;

  function css() {
    const style = STYLES[config.style] || STYLES.CLEAR;
    const night = dark();
    const tint = config.style === 'TINTED' && !config.white;
    const base = night ? '18,18,24' : '255,255,255';
    const fill = config.white ? Math.min(style.fill + 0.12, 0.75) : style.fill;
    const panel = `rgba(${base},${fill})`;
    const bar = `rgba(${base},${Math.min(fill + 0.18, 0.85)})`;
    const edge = night ? 'rgba(255,255,255,.14)' : 'rgba(255,255,255,.85)';
    const canvas = night ? '#0b0b12' : '#f6f7fb';
    const strong = config.white ? '33' : (night ? '66' : '55');
    const soft = config.white ? '1f' : '33';
    const a = config.accent;
    return `
      html { background: ${canvas} !important; }
      html::before {
        content: ""; position: fixed; inset: 0; z-index: -1; pointer-events: none;
        background:
          radial-gradient(60vmax 60vmax at 0% 0%, ${a}${strong}, transparent 70%),
          radial-gradient(55vmax 55vmax at 100% 35%, ${a}${soft}, transparent 70%),
          radial-gradient(65vmax 65vmax at 20% 100%, ${a}${strong}, transparent 70%);
      }
      [${MARK}] { background-color: ${tint ? `color-mix(in srgb, ${a} 14%, ${panel})` : panel} !important; }
      [${MARK}="page"] { background-color: transparent !important; }
      [${MARK}="card"] { box-shadow: inset 0 0 0 1px ${edge} !important; }
      [${MARK}="bar"] {
        background-color: ${bar} !important;
        backdrop-filter: blur(${style.blur}px) saturate(160%) !important;
      }`;
  }

  function classify(el) {
    if (el.matches(SKIP) || el.closest('.html5-video-player')) return;
    const computed = getComputedStyle(el);
    const tone = surfaceTone(parse(computed.backgroundColor));
    // A dark block on a light page (or the reverse) is design, not a surface.
    if (tone !== (dark() ? 'dark' : 'light')) return;
    const box = el.getBoundingClientRect();
    if (box.width < 40 || box.height < 24) return;
    const floating = computed.position === 'fixed' || computed.position === 'sticky';
    const wide = box.width >= innerWidth * 0.95;
    let kind = 'card';
    if (floating) kind = 'bar';
    else if (el === document.body || (wide && box.height >= innerHeight * 0.9)) kind = 'page';
    el.setAttribute(MARK, kind);
  }

  function scan() {
    pending = null;
    if (!document.body) return;
    classify(document.body);
    const all = document.body.getElementsByTagName('*');
    for (let i = 0; i < all.length && i < 4000; i++) {
      if (!all[i].hasAttribute(MARK)) classify(all[i]);
    }
  }

  function remove() {
    observer?.disconnect();
    observer = null;
    clearTimeout(pending);
    pending = null;
    document.getElementById(STYLE_ID)?.remove();
    document.querySelectorAll(`[${MARK}]`).forEach((el) => el.removeAttribute(MARK));
  }

  function apply() {
    remove();
    if (!config || !config.enabled) return;
    // Measure the page's own colours first, then add ours.
    scan();
    const style = document.createElement('style');
    style.id = STYLE_ID;
    style.textContent = css();
    (document.head || document.documentElement).appendChild(style);
    observer = new MutationObserver(() => {
      if (!pending) pending = setTimeout(scan, 700);
    });
    observer.observe(document.body, { childList: true, subtree: true });
  }

  browser.storage.local.get('glass').then((stored) => {
    config = stored.glass;
    apply();
  });
  browser.storage.onChanged.addListener((changes) => {
    if (!changes.glass) return;
    config = changes.glass.newValue;
    apply();
  });
  matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => setTimeout(apply, 300));
})();
