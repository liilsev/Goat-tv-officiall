// Reader mode: the article's text and pictures on a calm page, drawn over the site.
(() => {
  if (window.top !== window) return;
  let host = null;
  let size = 18;

  const textOf = (element) =>
    Array.from(element.querySelectorAll("p")).reduce((total, p) => total + p.textContent.trim().length, 0);

  // The smallest block that still holds most of the paragraphs.
  function articleRoot() {
    let best = document.body;
    const total = textOf(document.body);
    for (const element of document.querySelectorAll("article, main, section, div")) {
      const length = textOf(element);
      if (length > total * 0.6 && element !== best && best.contains(element)) best = element;
    }
    return best;
  }

  function copy(root, into) {
    const wanted = "h1, h2, h3, h4, p, li, blockquote, pre, img";
    for (const node of root.querySelectorAll(wanted)) {
      if (node.closest("nav, aside, footer, header nav, form")) continue;
      if (node.tagName !== "LI" && node.parentElement.closest("li, blockquote")) continue;
      let element;
      if (node.tagName === "IMG") {
        if (!node.src || node.naturalWidth < 200) continue;
        element = document.createElement("img");
        element.src = node.currentSrc || node.src;
        element.alt = node.alt;
      } else {
        const text = node.textContent.trim();
        if (!text) continue;
        element = document.createElement(node.tagName === "LI" ? "p" : node.tagName.toLowerCase());
        element.textContent = (node.tagName === "LI" ? "• " : "") + text;
      }
      element.dir = "auto";
      into.appendChild(element);
    }
  }

  function close() {
    if (host) host.remove();
    host = null;
  }

  function open() {
    host = document.createElement("div");
    host.style.cssText = "position:fixed;inset:0;z-index:2147483647";
    const shadow = host.attachShadow({ mode: "closed" });
    const style = document.createElement("style");
    style.textContent = `
      .page{position:absolute;inset:0;overflow:auto;background:#fbf8f2;color:#222;padding:16px 20px 120px;
        font-family:Georgia,serif;line-height:1.7}
      @media (prefers-color-scheme: dark){.page{background:#161616;color:#e8e6e1}}
      h1,h2,h3,h4{line-height:1.3} img{max-width:100%;height:auto;border-radius:12px}
      pre{white-space:pre-wrap;font-size:.85em}
      .bar{position:sticky;top:0;display:flex;gap:8px;justify-content:flex-end}
      button{font:600 15px sans-serif;border:0;border-radius:20px;padding:10px 16px;background:#2f6fed;color:#fff}`;
    const page = document.createElement("div");
    page.className = "page";
    const bar = document.createElement("div");
    bar.className = "bar";
    const text = document.createElement("div");
    text.style.fontSize = size + "px";
    const button = (label, action) => {
      const element = document.createElement("button");
      element.textContent = label;
      element.addEventListener("click", action);
      bar.appendChild(element);
    };
    const resize = (step) => {
      size = Math.min(30, Math.max(14, size + step));
      text.style.fontSize = size + "px";
    };
    button("A−", () => resize(-2));
    button("A+", () => resize(2));
    button("✕", close);
    const title = document.createElement("h1");
    title.dir = "auto";
    title.textContent = document.title;
    text.appendChild(title);
    copy(articleRoot(), text);
    page.append(bar, text);
    shadow.append(style, page);
    document.documentElement.appendChild(host);
  }

  function connect() {
    const port = browser.runtime.connectNative("goat_reader");
    port.onMessage.addListener((message) => {
      if (message && message.type === "toggle") host ? close() : open();
    });
  }

  connect();
  // Pages restored from the back cache need a new connection.
  window.addEventListener("pageshow", (event) => { if (event.persisted) connect(); });
})();
