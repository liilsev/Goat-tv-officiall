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

  const pen = document.createElement('canvas').getContext('2d', { willReadFrequently: true });
  const colors = new Map();

  // Painting the colour understands every format a site may use (rgb, oklch, lab...).
  const parse = (color) => {
    if (!colors.has(color)) {
      pen.clearRect(0, 0, 1, 1);
      pen.fillStyle = 'rgba(0,0,0,0)';
      pen.fillStyle = color;
      pen.fillRect(0, 0, 1, 1);
      const [r, g, b, a] = pen.getImageData(0, 0, 1, 1).data;
      colors.set(color, { r, g, b, a: a / 255 });
    }
    return colors.get(color);
  };

  // Only nearly grey, very light or very dark backgrounds are page surfaces.
  const surfaceTone = (c) => {
    if (c.a < 0.85) return null;
    const max = Math.max(c.r, c.g, c.b);
    const min = Math.min(c.r, c.g, c.b);
    if (max - min > 36) return null;
    if (min >= 215) return 'light';
    if (max <= 70) return 'dark';
    return null;
  };

  // The page's own look decides, so a dark site stays dark even in a light browser.
  let tone = 'light';
  let plainBackdrop = true;

  function readPage() {
    const found = [];
    let el = document.elementFromPoint(innerWidth / 2, innerHeight / 2) || document.body;
    for (; el; el = el.parentElement) found.push(el);
    for (const node of [...found, document.body, document.documentElement]) {
      const color = parse(getComputedStyle(node).backgroundColor);
      if (color.a < 0.85) continue;
      const box = node.getBoundingClientRect();
      const root = node === document.body || node === document.documentElement;
      if (!root && (box.width < innerWidth * 0.9 || box.height < innerHeight * 0.6)) continue;
      const own = surfaceTone(color);
      // A coloured page keeps its own background.
      plainBackdrop = own !== null;
      tone = own || tone;
      return;
    }
    // No background at all: browsers paint white, unless the text says it is a dark page.
    const text = parse(getComputedStyle(document.body).color);
    tone = text.r + text.g + text.b > 450 ? 'dark' : 'light';
    plainBackdrop = true;
  }

  function css() {
    const style = STYLES[config.style] || STYLES.CLEAR;
    const night = tone === 'dark';
    const a = config.accent;
    const base = night ? '18,18,24' : '255,255,255';
    const fill = config.white ? Math.min(style.fill + 0.12, 0.75) : style.fill;
    const tinted = (color) => config.style === 'TINTED' && !config.white
      ? `color-mix(in srgb, ${a} 14%, ${color})` : color;
    const panel = tinted(`rgba(${base},${fill})`);
    const bar = tinted(`rgba(${base},${Math.min(fill + 0.3, 0.86)})`);
    const edge = night ? 'rgba(255,255,255,.14)' : 'rgba(255,255,255,.85)';
    const outline = night ? 'rgba(255,255,255,.08)' : 'rgba(90,80,140,.18)';
    const shadow = night ? 'rgba(0,0,0,.5)' : 'rgba(40,30,90,.16)';
    const strong = config.white ? '33' : (night ? '66' : '55');
    const soft = config.white ? '1f' : '33';
    const backdrop = plainBackdrop ? `
      html { background: ${night ? '#0b0b12' : '#f6f7fb'} !important; }
      html::before {
        content: ""; position: fixed; inset: 0; z-index: -2147483647; pointer-events: none;
        background:
          radial-gradient(60vmax 60vmax at 0% 0%, ${a}${strong}, transparent 70%),
          radial-gradient(55vmax 55vmax at 100% 35%, ${a}${soft}, transparent 70%),
          radial-gradient(65vmax 65vmax at 20% 100%, ${a}${strong}, transparent 70%);
      }` : '';
    return `${backdrop}
      [${MARK}="page"] { background-color: transparent !important; }
      [${MARK}="card"], [${MARK}="article"], [${MARK}="feed"] {
        background-color: ${panel} !important;
        border-radius: 18px !important;
        box-shadow: inset 0 0 0 1px ${edge}, 0 0 0 1px ${outline}, 0 6px 18px ${shadow} !important;
      }
      [data-goat-space] {
        margin: 12px 8px !important;
        width: auto !important;
        max-width: calc(100% - 16px) !important;
      }
      [data-goat-pad] { padding: 10px !important; box-sizing: border-box !important; }
      [${MARK}="inner"] { background-color: rgba(${base},.22) !important; }
      [${MARK}="bar"], [${MARK}="blur"] { background-color: ${bar} !important; }
      [${MARK}="blur"] { backdrop-filter: blur(${style.blur}px) saturate(160%) !important; }
      [${MARK}="popup"] { background-color: rgba(${base},.94) !important; }`;
  }

  // Blur would trap fixed children inside the element, so those keep a plain fill.
  function holdsFixed(el) {
    const inside = el.getElementsByTagName('*');
    if (inside.length > 300) return true;
    return [...inside].some((child) => getComputedStyle(child).position === 'fixed');
  }

  function classify(el) {
    if (el.hasAttribute(MARK) || el.matches(SKIP) || el.closest('.html5-video-player')) return;
    const computed = getComputedStyle(el);
    const color = parse(computed.backgroundColor);
    const box = el.getBoundingClientRect();
    if (box.width < 40 || box.height < 24) return;

    // Flat sites draw no cards of their own; give their articles one.
    if (color.a === 0 && el.matches('article,[role="article"]') && box.width >= 200 && box.height >= 80) {
      if (!el.parentElement?.closest(`[${MARK}="card"],[${MARK}="article"]`)) el.setAttribute(MARK, 'article');
      return;
    }
    // A dark block on a light page (or the reverse) is design, not a surface.
    if (surfaceTone(color) !== tone) return;

    const position = computed.position;
    const floating = position === 'fixed' || position === 'sticky';
    const popup = el.matches('dialog,[role="dialog"],[role="menu"],[role="listbox"],[aria-modal="true"]') ||
      (position === 'absolute' && +computed.zIndex > 0) ||
      (position === 'fixed' && box.height > innerHeight * 0.3);
    const wide = box.width >= innerWidth * 0.95;
    let kind = 'card';
    // Menus and sheets must stay readable over the page.
    if (popup) kind = 'popup';
    else if (floating) kind = box.height <= innerHeight * 0.3 && !holdsFixed(el) ? 'blur' : 'bar';
    else if (el === document.body || (wide && box.height >= innerHeight * 0.9) ||
      el.querySelector(`[${MARK}="feed"]`)) kind = 'page';
    // Surfaces inside a card stay faint, so layers do not pile up.
    else if (el.parentElement?.closest(CARDS) || box.height < 48 || box.width < 100) kind = 'inner';
    el.setAttribute(MARK, kind);
  }

  const CARDS = `[${MARK}="feed"],[${MARK}="card"],[${MARK}="article"],[${MARK}="bar"],[${MARK}="blur"],[${MARK}="popup"]`;

  // Repeated blocks (videos, posts, results) become cards even without a box of their own.
  function markFeedItem(el) {
    if (el.hasAttribute(MARK) || el.matches(SKIP) || el.closest('nav,header,footer,.html5-video-player')) return;
    if (el.closest(CARDS)) return;
    const box = el.getBoundingClientRect();
    if (box.width < innerWidth * 0.4 || box.height < 90 || box.height > innerHeight * 1.2) return;
    if (!el.textContent.trim() && !el.querySelector('img,video')) return;
    const computed = getComputedStyle(el);
    const color = parse(computed.backgroundColor);
    if (color.a > 0.1 && surfaceTone(color) !== tone) return;
    if (computed.position === 'fixed' || computed.position === 'sticky') return;
    el.setAttribute(MARK, 'feed');
    // Space the cards apart where that cannot upset a grid or a positioned list.
    const parent = getComputedStyle(el.parentElement);
    const stacked = parent.display === 'block' || parent.flexDirection === 'column';
    if (stacked && computed.position !== 'absolute') el.setAttribute('data-goat-space', '');
    if (parseFloat(computed.paddingLeft) < 6) el.setAttribute('data-goat-pad', '');
  }

  function markFeeds() {
    for (const parent of [document.body, ...document.body.getElementsByTagName('*')].slice(0, 6000)) {
      if (parent.children.length < 3) continue;
      const groups = new Map();
      for (const child of parent.children) {
        const key = child.tagName + ' ' + (child.classList[0] || '');
        if (!groups.has(key)) groups.set(key, []);
        groups.get(key).push(child);
      }
      for (const items of groups.values()) {
        // Plain paragraphs and headings of an article are text, not a feed.
        if (items.length >= 3 && !/^(P|H[1-6]|BR|SPAN)$/.test(items[0].tagName)) items.forEach(markFeedItem);
      }
    }
  }

  function scan() {
    pending = null;
    if (!document.body) return;
    // Our own colours are switched off while the page's are measured.
    const sheet = document.getElementById(STYLE_ID)?.sheet;
    if (sheet) sheet.disabled = true;
    markFeeds();
    classify(document.body);
    const all = document.body.getElementsByTagName('*');
    for (let i = 0; i < all.length && i < 8000; i++) {
      classify(all[i]);
    }
    if (sheet) sheet.disabled = false;
  }

  function remove() {
    observer?.disconnect();
    observer = null;
    clearTimeout(pending);
    pending = null;
    document.getElementById(STYLE_ID)?.remove();
    document.querySelectorAll(`[${MARK}]`).forEach((el) => {
      [MARK, 'data-goat-space', 'data-goat-pad'].forEach((name) => el.removeAttribute(name));
    });
  }

  function apply() {
    remove();
    if (!config || !config.enabled) return;
    if (!document.body) return;
    // Measure the page's own colours first, then add ours.
    readPage();
    scan();
    const style = document.createElement('style');
    style.id = STYLE_ID;
    style.textContent = css();
    (document.head || document.documentElement).appendChild(style);
    observer = new MutationObserver(() => {
      if (pending) return;
      pending = setTimeout(() => {
        // Some sites rebuild their page and drop our style.
        if (!style.isConnected) document.documentElement.appendChild(style);
        scan();
      }, 700);
    });
    observer.observe(document.documentElement, { childList: true, subtree: true });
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
  // Late stylesheets and themes: look again once everything has loaded.
  addEventListener('load', () => setTimeout(apply, 600));
})();
