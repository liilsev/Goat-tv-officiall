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
    const preset = STYLES[config.style] || STYLES.CLEAR;
    const style = { fill: config.fill ?? preset.fill, blur: config.blur ?? preset.blur };
    const night = tone === 'dark';
    const a = config.accent;
    const base = night ? '18,18,24' : '255,255,255';
    const fill = config.white ? Math.min(style.fill + 0.12, 0.75) : style.fill;
    const tinted = (color) => (config.tinted || config.style === 'TINTED') && !config.white
      ? `color-mix(in srgb, ${a} 14%, ${color})` : color;
    const panel = tinted(`rgba(${base},${fill})`);
    // Sticky bars are repainted on every scroll, so they are nearly solid instead of blurred.
    const bar = tinted(`rgba(${base},.94)`);
    const edge = night ? 'rgba(255,255,255,.14)' : 'rgba(255,255,255,.85)';
    const outline = night ? 'rgba(255,255,255,.08)' : 'rgba(90,80,140,.18)';
    const shadow = night ? 'rgba(0,0,0,.5)' : 'rgba(40,30,90,.16)';
    const strong = config.white ? '33' : (night ? '66' : '55');
    const soft = config.white ? '1f' : '33';
    let picture = '';
    let ground = night ? '#0b0b12' : '#f6f7fb';
    if (config.wallpaper && config.wallpaper.startsWith('color:')) {
      // The page keeps its own text color, so the chosen color is softened when it would hide it.
      const hex = config.wallpaper.slice(6);
      const [r, g, bl] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
      const dark = 0.2126 * r + 0.7152 * g + 0.0722 * bl < 110;
      ground = dark === night ? hex : `color-mix(in srgb, ${hex} ${night ? 40 : 30}%, ${ground})`;
      picture = 'none';
    } else if (config.wallpaper) {
      const photo = config.wallpaper === 'custom' || config.wallpaper.startsWith('photo_') || config.wallpaper.startsWith('goat_');
      const source = config.wallpaper === 'custom'
        ? config.picture
        : browser.runtime.getURL(`walls/${config.wallpaper}${photo ? '' : `_${night ? 'dark' : 'light'}`}.jpg`);
      // Photos get the same veil as on the home page, so the page's text stays readable.
      const veil = night ? 'rgba(0,0,0,.45)' : 'rgba(255,255,255,.55)';
      if (source) {
        picture = `${photo ? `linear-gradient(${veil}, ${veil}), ` : ''}url("${source}") center / cover no-repeat`;
      }
    }
    const backdrop = plainBackdrop ? `
      html { background: ${ground} !important; }
      html::before {
        content: ""; position: fixed; inset: 0; z-index: -2147483647; pointer-events: none;
        background:
          radial-gradient(60vmax 60vmax at 0% 0%, ${a}${strong}, transparent 70%),
          radial-gradient(55vmax 55vmax at 100% 35%, ${a}${soft}, transparent 70%),
          radial-gradient(65vmax 65vmax at 20% 100%, ${a}${strong}, transparent 70%);
        ${picture === 'none' ? 'background: none;' : picture ? `background: ${picture}, ${ground};` : ''}
      }` : '';
    return `${backdrop}
      [${MARK}="page"] { background-color: transparent !important; }
      [${MARK}="card"], [${MARK}="article"], [${MARK}="feed"] {
        background-color: ${panel} !important;
        border-radius: 18px !important;
        box-shadow: inset 0 0 0 1px ${edge}, 0 0 0 1px ${outline}, 0 6px 18px ${shadow} !important;
      }
      [${MARK}="sheet"] {
        background-color: rgba(${base},.84) !important;
        backdrop-filter: blur(36px) saturate(150%) !important;
        border-radius: 20px 20px 0 0 !important;
        box-shadow: 0 -6px 24px ${shadow} !important;
      }
      [${MARK}="sheet"][data-goat-noblur] { background-color: rgba(${base},.97) !important; backdrop-filter: none !important; }
      [${MARK}="onlight"] { background-color: rgba(15,15,15,.92) !important; }
      [${MARK}="ondark"] { background-color: rgba(255,255,255,.92) !important; }
      [data-goat-space] {
        margin: 12px 8px !important;
        width: calc(100% - 16px) !important;
        max-width: calc(100% - 16px) !important;
        box-sizing: border-box !important;
      }
      [data-goat-thumb] { border-radius: 14px !important; overflow: hidden !important; }
      [data-goat-pad] { padding: 10px !important; box-sizing: border-box !important; }
      [${MARK}="inner"] { background-color: rgba(${base},.22) !important; }
      [${MARK}="bar"], [${MARK}="blur"] { background-color: ${bar} !important; }
      [${MARK}="popup"] { background-color: rgba(${base},.94) !important; }
      [${MARK}="float"] {
        background-color: rgba(${base},.9) !important;
        backdrop-filter: blur(${Math.max(style.blur, 28)}px) saturate(140%) !important;
        border-radius: 18px !important;
        box-shadow: 0 6px 24px ${shadow} !important;
      }
      [${MARK}="float"][data-goat-noblur] { background-color: rgba(${base},.97) !important; backdrop-filter: none !important; }`;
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

  const CARDS = `[${MARK}="onlight"],[${MARK}="ondark"],[${MARK}="feed"],[${MARK}="card"],[${MARK}="article"],[${MARK}="bar"],[${MARK}="blur"],[${MARK}="popup"],[${MARK}="float"]`;

  // Repeated blocks (videos, posts, results) become cards even without a box of their own.
  function markFeedItem(el) {
    const sheet = el.closest(`[${MARK}="sheet"]`);
    if (el.hasAttribute(MARK) || el.matches(SKIP) || el.closest('nav,footer,.html5-video-player')) return;
    if (!sheet && el.closest('header')) return;
    if (el.closest(CARDS)) return;
    const box = el.getBoundingClientRect();
    if (box.width < innerWidth * 0.4 || box.height < (sheet ? 60 : 90) || box.height > innerHeight * 1.2) return;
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

  function markFeeds(parents) {
    for (const parent of parents) {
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

  const SHEETS = 'dialog[open],[role="dialog"],[aria-modal="true"],ytm-engagement-panel,ytm-bottom-sheet-renderer,' +
    'bottom-sheet-container,[class*="bottom-sheet"],[class*="engagement-panel"],[class*="drawer"]';

  // Is something else painted underneath? Then the element floats over the page.
  function coversContent(el, box) {
    const x = box.left + box.width / 2;
    const y = Math.min(Math.max(box.top + box.height / 2, 1), innerHeight - 1);
    return document.elementsFromPoint(x, y).some((other) =>
      other !== el && !el.contains(other) && !other.contains(el) &&
      (/^(IMG|VIDEO)$/.test(other.tagName) || [...other.childNodes].some((n) => n.nodeType === 3 && n.textContent.trim())));
  }

  // Panels that slide over the page (comments, menus, drawers) must never be see-through.
  function markSheet(el) {
    if (el.closest(`[${MARK}="sheet"]`)) return;
    const box = el.getBoundingClientRect();
    if (box.width < innerWidth * 0.6 || box.height < innerHeight * 0.3 || box.top >= innerHeight) return;
    const computed = getComputedStyle(el);
    if (computed.visibility === 'hidden' || +computed.opacity === 0) return;
    const named = el.matches(SHEETS);
    const floating = computed.position === 'fixed' || computed.position === 'absolute';
    if (!named && !(floating && surfaceTone(parse(computed.backgroundColor)) === tone && coversContent(el, box))) return;
    // A dimming layer behind a dialog is see-through on purpose.
    const color = parse(computed.backgroundColor);
    if (color.a > 0 && color.a < 0.85) return;
    el.querySelectorAll(`[${MARK}]`).forEach((child) => {
      [MARK, 'data-goat-space', 'data-goat-pad'].forEach((name) => child.removeAttribute(name));
    });
    el.setAttribute(MARK, 'sheet');
    if (holdsFixed(el)) el.setAttribute('data-goat-noblur', '');
  }

  const NOTICES = '[class*="cookie" i],[id*="cookie" i],[class*="consent" i],[id*="consent" i],[class*="gdpr" i]';

  function isFixed(el) {
    for (let node = el; node && node !== document.body; node = node.parentElement) {
      if (getComputedStyle(node).position === 'fixed') return true;
    }
    return false;
  }

  // Cookie notices and other boxes floating over the page need a blurred, solid backing.
  function markFloat(el) {
    if (el === document.body || el.matches(SKIP) || el.closest(`[${MARK}="float"],.html5-video-player`)) return;
    const computed = getComputedStyle(el);
    const notice = el.matches(NOTICES);
    if (computed.position !== 'fixed' && !(notice && isFixed(el))) return;
    const fits = (node) => {
      const box = node.getBoundingClientRect();
      return box.width >= innerWidth * 0.6 && box.height >= 90 && box.height <= innerHeight * 0.85;
    };
    if (computed.visibility === 'hidden' || +computed.opacity === 0 || !el.textContent.trim()) return;
    // The wrapper is often invisible: blur the box that is actually painted.
    const panel = [el, ...el.querySelectorAll('*')].slice(0, 60)
      .find((node) => fits(node) && (node.hasAttribute(MARK) || parse(getComputedStyle(node).backgroundColor).a > 0.2));
    if (!panel) return;
    panel.querySelectorAll(`[${MARK}]`).forEach((child) => {
      [MARK, 'data-goat-space', 'data-goat-pad'].forEach((name) => child.removeAttribute(name));
    });
    ['data-goat-space', 'data-goat-pad'].forEach((name) => panel.removeAttribute(name));
    panel.setAttribute(MARK, 'float');
    if (holdsFixed(panel)) panel.setAttribute('data-goat-noblur', '');
  }

  // A clear top bar that relied on a dark page behind it would lose its white text.
  function markBar(el) {
    if (el.hasAttribute(MARK)) return;
    const computed = getComputedStyle(el);
    if (computed.position !== 'fixed' && computed.position !== 'sticky' && el.tagName !== 'HEADER' &&
      !el.tagName.endsWith('TOPBAR-RENDERER')) return;
    const box = el.getBoundingClientRect();
    if (box.width < innerWidth * 0.9 || box.height < 32 || box.height > innerHeight * 0.2) return;
    if (parse(computed.backgroundColor).a > 0.5) return;
    const texts = [el, ...el.querySelectorAll('*')].filter((node) =>
      [...node.childNodes].some((n) => n.nodeType === 3 && n.textContent.trim()));
    if (!texts.length) return;
    const light = texts.filter((node) => {
      const c = parse(getComputedStyle(node).color);
      return c.r + c.g + c.b > 600;
    }).length > texts.length / 2;
    if (light === (tone === 'light')) el.setAttribute(MARK, light ? 'onlight' : 'ondark');
  }

  // Round a thumbnail together with the boxes that crop it to the same width.
  function markThumb(img) {
    if (img.tagName !== 'IMG' || img.closest('.html5-video-player')) return;
    const card = img.closest(`[${MARK}="card"],[${MARK}="article"],[${MARK}="feed"]`);
    if (!card) return;
    const box = img.getBoundingClientRect();
    if (box.width < 100 || box.height < 56) return;
    img.setAttribute('data-goat-thumb', '');
    for (let el = img.parentElement; el && el !== card; el = el.parentElement) {
      const outer = el.getBoundingClientRect();
      if (!outer.height) continue;
      if (Math.abs(outer.width - box.width) > 6 || outer.height > box.height + 6) break;
      el.setAttribute('data-goat-thumb', '');
    }
  }

  function mark(elements, parents) {
    elements.forEach(markSheet);
    elements.forEach(markBar);
    markFeeds(parents);
    elements.forEach(classify);
    elements.forEach(markThumb);
    elements.forEach(markFloat);
  }

  // The first look at the page: everything once.
  function scanPage() {
    const all = [document.body, ...document.body.getElementsByTagName('*')].slice(0, 6000);
    mark(all, all);
  }

  // Later only what is new or changed, so a playing video is not slowed down.
  const added = new Set();
  const changed = new Set();

  function scanChanges() {
    pending = null;
    if (document.hidden) return;
    const elements = new Set();
    for (const root of added) {
      if (!root.isConnected) continue;
      elements.add(root);
      for (const el of root.getElementsByTagName('*')) {
        if (elements.size >= 800) break;
        elements.add(el);
      }
    }
    changed.forEach((el) => { if (el.isConnected) { markSheet(el); markFloat(el); } });
    added.clear();
    changed.clear();
    const list = [...elements];
    mark(list, new Set([...list, ...list.map((el) => el.parentElement).filter(Boolean)]));
  }

  function collect(records) {
    for (const record of records) {
      if (record.target.closest?.('.html5-video-player,video')) continue;
      if (record.type === 'attributes') {
        if (changed.size < 100) changed.add(record.target);
        continue;
      }
      for (const node of record.addedNodes) {
        if (node.nodeType === 1 && added.size < 200 && !node.matches(SKIP)) added.add(node);
      }
    }
    if (!pending && (added.size || changed.size)) {
      // Player controls change the page constantly; restyling can wait while a video runs.
      const playing = Array.from(document.querySelectorAll('video')).some((v) => !v.paused && !v.ended);
      pending = setTimeout(scanChanges, playing ? 6000 : 1200);
    }
  }

  function remove() {
    observer?.disconnect();
    observer = null;
    clearTimeout(pending);
    pending = null;
    added.clear();
    changed.clear();
    document.getElementById(STYLE_ID)?.remove();
    document.querySelectorAll(`[${MARK}]`).forEach((el) => {
      [MARK, 'data-goat-space', 'data-goat-pad', 'data-goat-noblur', 'data-goat-thumb'].forEach((name) => el.removeAttribute(name));
    });
  }

  function apply() {
    remove();
    if (!config || !config.enabled) return;
    if (!document.body) return;
    // Measure the page's own colours first, then add ours.
    readPage();
    scanPage();
    const style = document.createElement('style');
    style.id = STYLE_ID;
    style.textContent = css();
    (document.head || document.documentElement).appendChild(style);
    observer = new MutationObserver((records) => {
      // Some sites rebuild their page and drop our style.
      if (!style.isConnected) document.documentElement.appendChild(style);
      collect(records);
    });
    observer.observe(document.documentElement, {
      childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'hidden', 'open'],
    });
  }

  // Thumbnails often load after the page was scanned.
  document.addEventListener('load', (event) => {
    if (observer) markThumb(event.target);
  }, true);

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
