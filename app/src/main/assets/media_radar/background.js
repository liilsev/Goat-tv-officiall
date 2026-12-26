(() => {
  const NATIVE_APP = "goat_media_radar";
  const MIN_VIDEO_BYTES = 1024 * 1024; // 1 MB strict minimum for VIDEO items
  const MIN_AUDIO_BYTES = 24 * 1024;

  const VIDEO_RE = /\.(mp4|webm|m4v|mov)(\?|#|$)/i;
  const AUDIO_RE = /\.(mp3|m4a|aac|ogg|wav|flac)(\?|#|$)/i;
  const STREAM_RE = /\.(m3u8|mpd)(\?|#|$)/i;
  const SUB_RE = /\.(vtt|srt|ass|ssa|ttml)(\?|#|$)/i;

  const AD_DOMAIN_RE = /(?:^|\.)(doubleclick\.net|googlesyndication\.com|googleadservices\.com|google-analytics\.com|googletagmanager\.com|imasdk\.googleapis\.com|adservice\.google\.com|adsrvr\.org|adnxs(?:-simple)?\.com|advertising\.com|adform\.net|adroll\.com|pubmatic\.com|rubiconproject\.com|openx\.net|casalemedia\.com|criteo\.(?:com|net)|taboola\.com|outbrain\.com|mgid\.com|revcontent\.com|teads\.tv|spotxchange\.com|spotx\.tv|springserve\.com|tremorhub\.com|connatix\.com|aniview\.com|primis\.tech|exoclick\.com|exosrv\.com|trafficjunky\.net|trafficfactory\.biz|juicyads\.com|popads\.net|popcash\.net|propellerads\.com|vungle\.com|applovin\.com|adcolony\.com|tapjoy\.com|chartboost\.com|mopub\.com|inmobi\.com|ironsrc\.com|bidswitch\.net|smartadserver\.com|amazon-adsystem\.com|moatads\.com|adsafeprotected\.com|doubleverify\.com|innovid\.com|flashtalking\.com|serving-sys\.com|eyeblaster\.net|freewheel\.tv|fwmrm\.net|yieldmo\.com|33across\.com|gumgum\.com|kargo\.com|media\.net|sharethrough\.com|vidazoo\.com|playwire\.com|bidgear\.com|clickadu\.com|adsterra\.com|hilltopads\.com|a-ads\.com|2mdn\.net|adtechus\.com|admob\.com|realsrv\.com|magsrv\.com|adsco\.re|adspyglass\.com|scorecardresearch\.com|quantserve\.com|omtrdc\.net|demdex\.net|krxd\.net|adobedtm\.com|yandexadexchange\.net|ads\.yahoo\.com|ads\.twitter\.com|ads-api\.twitter\.com|an\.facebook\.com|tr\.facebook\.com|analytics\.tiktok\.com|hotjar\.com)$/i;
  const AD_SUBDOMAIN_RE = /^(ads|adserver|adservice|pagead|vast|vpaid|pixel|beacon|telemetry|analytics|tracking)\./i;
  const AD_PATH_RE = /\/(?:ads|ad|adserver|adsystem|advert|advertisement|advertisements|preroll|pre-roll|midroll|mid-roll|postroll|post-roll|vast|vpaid|ima|instream|outstream|bumper|creative|creatives|doubleclick|pagead|gampad|syndication|ad_break|adbreak|video-ad|videoad|ad-assets|beacon|telemetry|tracking|previews?|hover-previews?|storyboards?|sprites?)(?:\/|$|\?)/i;
  const JUNK_FILE_RE = /(?:^|[/_\-.])(?:preroll|pre-roll|midroll|mid-roll|postroll|post-roll|vast|vpaid|doubleclick|pagead|adsense|adbreak|ad_break|videoad|video_ad|ad_video|sponsored_ad|adunit|adcreative|bumper|commercial|blank|empty|spacer|pixel|dummy|placeholder|silent|loader|loading|spinner|thumb|thumbnail|hover|sprite|storyboard|scrub|banner|hero|bg|background)(?:\d*)?(?:$|[/_\-.])/i;
  const SEGMENT_FILE_RE = /^(?:init|seg|segment|chunk|frag|fragment)(?:[_-]?\d+)?(?:\.(?:mp4|m4v|m4s|m4a|ts|webm|aac))?$/i;
  const SEGMENT_EXT_RE = /\.(?:ts|m4s|m4f|cmfv|cmfa)$/i;
  const AD_QUERY_RE = /[?&](?:ad_type|adunit|ad_id|adid|vast_version|vpaid|preroll|gdfp_req|correlator|bytestart|byteend|adformat|ad_flags|oad)=/i;

  const YT_CHUNK_PARAMS = new Set(["range", "rn", "rbuf", "ump", "sabr", "alr"]);
  const YT_ITAG_LABELS = {
    18: "360p MP4",
    22: "720p MP4",
    37: "1080p MP4",
    43: "360p WEBM",
    133: "240p MP4 (Video)",
    134: "360p MP4 (Video)",
    135: "480p MP4 (Video)",
    136: "720p MP4 (Video)",
    137: "1080p MP4 (Video)",
    139: "48k M4A Audio",
    140: "128k M4A Audio",
    141: "256k M4A Audio",
    160: "144p MP4 (Video)",
    242: "240p WEBM (Video)",
    243: "360p WEBM (Video)",
    244: "480p WEBM (Video)",
    247: "720p WEBM (Video)",
    248: "1080p WEBM (Video)",
    249: "50k OPUS Audio",
    250: "70k OPUS Audio",
    251: "160k OPUS Audio",
    271: "1440p WEBM (Video)",
    298: "720p60 MP4 (Video)",
    299: "1080p60 MP4 (Video)",
    313: "2160p WEBM (Video)",
    394: "144p AV1 (Video)",
    395: "240p AV1 (Video)",
    396: "360p AV1 (Video)",
    397: "480p AV1 (Video)",
    398: "720p AV1 (Video)",
    399: "1080p AV1 (Video)",
    400: "1440p AV1 (Video)",
    401: "2160p AV1 (Video)"
  };

  function isYouTubeVideoPlaybackUrl(rawUrl) {
    try {
      const u = new URL(rawUrl);
      const host = (u.hostname || "").toLowerCase();
      return (host.includes("googlevideo.com") || host.includes("youtube.com")) &&
        (u.pathname || "").toLowerCase().includes("/videoplayback");
    } catch (_) {
      return false;
    }
  }

  function isYouTubeTimedTextUrl(rawUrl) {
    try {
      const u = new URL(rawUrl);
      return (u.hostname || "").toLowerCase().includes("youtube.com") &&
        (u.pathname || "").toLowerCase().includes("/api/timedtext");
    } catch (_) {
      return false;
    }
  }

  function normalizeYouTubeUrl(rawUrl) {
    if (!isYouTubeVideoPlaybackUrl(rawUrl)) return rawUrl;
    try {
      const u = new URL(rawUrl);
      YT_CHUNK_PARAMS.forEach((k) => u.searchParams.delete(k));
      u.hash = "";
      return u.toString();
    } catch (_) {
      return rawUrl;
    }
  }

  function extractYouTubeMeta(rawUrl, contentType) {
    try {
      const u = new URL(rawUrl);
      const mime = (u.searchParams.get("mime") || contentType || "").toLowerCase();
      const clenRaw = parseInt(u.searchParams.get("clen") || "", 10);
      const clen = !isNaN(clenRaw) && clenRaw > 0 ? clenRaw : -1;
      const itag = parseInt(u.searchParams.get("itag") || "", 10);
      const source = (u.searchParams.get("source") || "").toLowerCase();
      const id = u.searchParams.get("id") || u.searchParams.get("ei") || "";
      const isAd = source.includes("yt_ad") ||
        u.searchParams.has("adformat") ||
        u.searchParams.has("oad") ||
        u.searchParams.has("ad_flags");

      // YouTube frequently omits the mime query parameter from videoplayback
      // requests. The itag is the reliable fallback for audio-only/adaptive streams.
      const audioItags = new Set([139, 140, 141, 171, 172, 249, 250, 251, 256, 258, 335, 336]);
      const videoItags = new Set([18, 22, 37, 38, 43, 92, 93, 94, 95, 96, 133, 134, 135, 136, 137, 160, 242, 243, 244, 247, 248, 271, 298, 299, 313, 394, 395, 396, 397, 398, 399, 400, 401]);
      let category = null;
      if (mime.includes("mpegurl") || mime.includes("dash+xml")) category = "STREAM";
      else if (mime.startsWith("audio/") || audioItags.has(itag)) category = "AUDIO";
      else if (mime.startsWith("video/") || videoItags.has(itag)) category = "VIDEO";

      const label = (!isNaN(itag) && YT_ITAG_LABELS[itag]) ||
        (mime.includes("video/mp4") ? "MP4" :
         mime.includes("video/webm") ? "WEBM" :
         mime.includes("audio/mp4") ? "M4A Audio" :
         mime.includes("audio/webm") ? "OPUS Audio" : "YouTube Media");

      const dedupeKey = id && !isNaN(itag) ? `yt:${id}:${itag}` : (id ? `yt:${id}:${mime}` : "");
      return { mime, clen, itag, isAd, category, label, dedupeKey };
    } catch (_) {
      return null;
    }
  }

  function isJunkUrl(rawUrl, category) {
    try {
      const lowered = (rawUrl || "").trim().toLowerCase();
      if (!lowered || lowered.startsWith("data:") || lowered.startsWith("blob:")) return true;
      const parsed = new URL(rawUrl);
      const host = (parsed.hostname || "").toLowerCase();
      if (AD_DOMAIN_RE.test(host) || AD_SUBDOMAIN_RE.test(host)) return true;
      if (category === "SUBTITLE") return false;
      const path = parsed.pathname || "";
      if (AD_PATH_RE.test(path)) return true;
      if (AD_QUERY_RE.test(parsed.search || "")) return true;
      if (isYouTubeVideoPlaybackUrl(rawUrl)) {
        const meta = extractYouTubeMeta(rawUrl, "");
        if (meta && meta.isAd) return true;
        return false;
      }
      const last = path.split("/").pop() || "";
      if (last && (SEGMENT_EXT_RE.test(last) || SEGMENT_FILE_RE.test(last) || JUNK_FILE_RE.test(last))) return true;
      return false;
    } catch (_) {
      return false;
    }
  }

  const sentCache = new Map();
  const tabUrlMap = new Map();
  const tabTitleMap = new Map();
  const tabMediaMap = new Map(); // tabId -> { url, title, category, sizeBytes }
  let nativePort = null;
  let pendingQueue = [];
  let hitCount = 0;
  let useAppVideoPlayer = false;

  if (browser.tabs) {
    try {
      browser.tabs.query({}).then((tabs) => {
        (tabs || []).forEach((t) => {
          if (t && t.id != null) {
            if (t.url) tabUrlMap.set(t.id, t.url);
            if (t.title) tabTitleMap.set(t.id, t.title);
          }
        });
      }).catch(() => {});
      browser.tabs.onUpdated.addListener((tabId, changeInfo, tab) => {
        const u = (changeInfo && changeInfo.url) || (tab && tab.url);
        const title = (changeInfo && changeInfo.title) || (tab && tab.title);
        if (tabId != null && u) {
          const prev = tabUrlMap.get(tabId);
          if (prev && prev !== u) {
            tabMediaMap.delete(tabId);
          }
          tabUrlMap.set(tabId, u);
        }
        if (tabId != null && title) {
          tabTitleMap.set(tabId, title);
        }
      });
      browser.tabs.onRemoved.addListener((tabId) => {
        tabUrlMap.delete(tabId);
        tabTitleMap.delete(tabId);
        tabMediaMap.delete(tabId);
      });
    } catch (_) {}
  }

  function broadcastToTabs(payload) {
    if (!browser.tabs) return;
    browser.tabs.query({}).then((tabs) => {
      (tabs || []).forEach((tab) => {
        if (tab && tab.id != null) {
          browser.tabs.sendMessage(tab.id, payload).catch(() => {});
        }
      });
    }).catch(() => {});
  }

  function notifyTabLatestMedia(tabId, item, frameId) {
    if (tabId == null || tabId < 0 || !item || !item.url) return;
    if (item.category !== "STREAM" && item.category !== "VIDEO") return;
    if (item.category === "VIDEO" && item.sizeBytes > 0 && item.sizeBytes < MIN_VIDEO_BYTES) return;
    const prev = tabMediaMap.get(tabId);
    const preferNew = !prev ||
      (item.category === "VIDEO" && item.sizeBytes > (prev.sizeBytes || 0)) ||
      (prev.category !== "STREAM" && item.category === "STREAM") ||
      prev.url !== item.url;
    if (preferNew) {
      tabMediaMap.set(tabId, item);
      if (browser.tabs) {
        browser.tabs.sendMessage(tabId, {
          type: "LATEST_TAB_MEDIA",
          item: item
        }, Number.isInteger(frameId) ? { frameId } : {}).catch(() => {});
      }
    }
  }

  function resolveTabPageUrl(details) {
    // documentUrl is tied to the request's actual owning document and is more
    // reliable than the tab URL during SPA navigation (e.g. YouTube watch pages).
    if (details && details.documentUrl && details.documentUrl.startsWith("http")) {
      return details.documentUrl;
    }
    if (details && details.originUrl && details.originUrl.startsWith("http")) {
      return details.originUrl;
    }
    if (details && details.tabId != null && tabUrlMap.has(details.tabId)) {
      const mapped = tabUrlMap.get(details.tabId);
      if (mapped && (mapped.startsWith("http://") || mapped.startsWith("https://"))) {
        return mapped;
      }
    }
    return (details && details.url) || "";
  }

  function resolveTabTitle(details, fallback) {
    if (details && details.tabId != null && tabTitleMap.has(details.tabId)) {
      const t = (tabTitleMap.get(details.tabId) || "").replace(/\s*-\s*YouTube$/i, "").trim();
      if (t) return t.slice(0, 80);
    }
    return fallback;
  }

  function emitDiagnostic(status) {
    const payload = { type: "RADAR_DIAGNOSTIC", status: status };
    if (nativePort) {
      try { nativePort.postMessage(payload); return; } catch (_) { nativePort = null; }
    }
    try {
      browser.runtime.sendNativeMessage(NATIVE_APP, payload).catch(() => {});
    } catch (_) {}
  }

  function connectNative() {
    if (nativePort) return nativePort;
    try {
      const port = browser.runtime.connectNative(NATIVE_APP);
      nativePort = port;
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "RESCAN_ALL") {
          sentCache.clear();
          broadcastToTabs({ type: "RESCAN" });
          emitDiagnostic(`Ext v1.4 • Port active (${hitCount} hits)`);
        } else if (msg.type === "SKIP_AD" || msg.type === "RESTORE_SITE_PLAYER") {
          broadcastToTabs({ type: msg.type });
        } else if (msg.type === "SET_APP_PLAYER") {
          useAppVideoPlayer = Boolean(msg.enabled);
          broadcastToTabs({ type: "SET_APP_PLAYER", enabled: useAppVideoPlayer });
        }
      });
      port.onDisconnect.addListener(() => {
        nativePort = null;
        setTimeout(connectNative, 1500);
      });
      if (pendingQueue.length > 0) {
        const batch = pendingQueue.splice(0, pendingQueue.length);
        batch.forEach((payload) => {
          try { port.postMessage(payload); } catch (_) {}
        });
      }
      port.postMessage({ type: "RADAR_READY", version: "1.4.0" });
      return port;
    } catch (err) {
      nativePort = null;
      return null;
    }
  }

  function postToNative(payload) {
    const port = connectNative();
    if (port) {
      try {
        port.postMessage(payload);
        return;
      } catch (_) {
        nativePort = null;
      }
    }
    try {
      browser.runtime.sendNativeMessage(NATIVE_APP, payload).catch(() => {});
    } catch (_) {
      pendingQueue.push(payload);
      if (pendingQueue.length > 60) pendingQueue.shift();
    }
  }

  function isNewOrUpdated(cacheKey, sizeBytes) {
    const prev = sentCache.get(cacheKey);
    if (prev !== undefined && (sizeBytes <= 0 || prev === sizeBytes)) return false;
    sentCache.set(cacheKey, sizeBytes > 0 ? sizeBytes : 0);
    if (sentCache.size > 1500) {
      const firstKey = sentCache.keys().next().value;
      sentCache.delete(firstKey);
    }
    return true;
  }

  function inferFromMimeOrUrl(url, contentType) {
    const ct = (contentType || "").toLowerCase();
    if (ct.includes("mpegurl") || ct.includes("vnd.apple.mpegurl")) return "STREAM";
    if (ct.includes("dash+xml")) return "STREAM";
    if (ct.includes("mp2t")) return null;
    if (isYouTubeTimedTextUrl(url)) return "SUBTITLE";
    if (isYouTubeVideoPlaybackUrl(url)) {
      const meta = extractYouTubeMeta(url, contentType);
      if (meta && !meta.isAd && meta.category) return meta.category;
    }
    if (ct.startsWith("video/")) return "VIDEO";
    if (ct.startsWith("audio/")) return "AUDIO";
    if (ct.includes("text/vtt") || ct.includes("subrip") || ct.includes("ttml")) return "SUBTITLE";

    if (STREAM_RE.test(url)) return "STREAM";
    if (VIDEO_RE.test(url)) return "VIDEO";
    if (AUDIO_RE.test(url)) return "AUDIO";
    if (SUB_RE.test(url)) return "SUBTITLE";
    return null;
  }

  function filenameFromUrl(url, fallback) {
    try {
      const path = new URL(url).pathname;
      const last = decodeURIComponent(path.split("/").pop() || "");
      return last && last.length > 1 ? last.slice(0, 80) : fallback;
    } catch (_) {
      return fallback;
    }
  }

  function emitItems(pageUrl, pageTitle, items) {
    if (!items || !items.length) return;
    hitCount += items.length;
    postToNative({
      type: "MEDIA_DETECTED",
      pageUrl: pageUrl || "",
      pageTitle: pageTitle || "",
      items: items
    });
  }

  function getHeader(headers, name) {
    if (!headers || !headers.length) return "";
    const target = name.toLowerCase();
    for (const h of headers) {
      if (h.name && h.name.toLowerCase() === target) return h.value || "";
    }
    return "";
  }

  function buildYouTubeEntry(rawUrl, contentType, details, fallbackSize) {
    const cleanUrl = normalizeYouTubeUrl(rawUrl);
    const meta = extractYouTubeMeta(cleanUrl, contentType);
    if (!meta || meta.isAd || !meta.category) return null;
    // YouTube Content-Length may describe only one byte-range chunk, not the full media.
    // Trust clen= when present; otherwise keep size unknown instead of filtering a valid stream.
    const sizeBytes = meta.clen > 0 ? meta.clen : -1;
    if (meta.category === "VIDEO" && sizeBytes > 0 && sizeBytes < MIN_VIDEO_BYTES) return null;
    if (meta.category === "AUDIO" && sizeBytes > 0 && sizeBytes < MIN_AUDIO_BYTES) return null;

    const cacheKey = meta.dedupeKey || cleanUrl;
    if (!isNewOrUpdated(cacheKey, sizeBytes)) return null;

    const tabTitle = resolveTabTitle(details, "YouTube Video");
    return {
      url: cleanUrl,
      title: `${tabTitle} [${meta.label}]`,
      category: meta.category,
      contentType: contentType || meta.mime || "",
      sizeBytes: sizeBytes,
      resolution: "",
      durationSec: 0,
      thumbnailUrl: "",
      isDrm: false,
      language: "",
      label: meta.label
    };
  }

  // Relay messages from content.js
  browser.runtime.onMessage.addListener((msg, sender, sendResponse) => {
    if (!msg) return;
    if (msg.type === "GET_CONFIG") {
      const tabId = sender && sender.tab ? sender.tab.id : null;
      sendResponse({
        useAppVideoPlayer: useAppVideoPlayer,
        latestMedia: tabId != null ? tabMediaMap.get(tabId) || null : null
      });
      return;
    }
    if (msg.type === "RADAR_READY") {
      connectNative();
      emitDiagnostic(`Ext v1.4 • Content script active (${hitCount} hits)`);
      return;
    }
    if (msg.type === "INLINE_PLAYER_SYNC" || msg.type === "INLINE_PLAYER_CLOSE" || msg.type === "INLINE_PLAYER_EXPAND") {
      postToNative(msg);
      return;
    }
    if (msg.type !== "MEDIA_DETECTED" || !Array.isArray(msg.items)) return;
    // The content script's location.href tracks SPA route changes immediately;
    // sender.tab.url can briefly remain on the previous route.
    const tabUrl = msg.pageUrl || (sender && sender.tab && sender.tab.url) || "";
    const tabTitle = (sender && sender.tab && sender.tab.title) || msg.pageTitle || "";
    const tabId = sender && sender.tab ? sender.tab.id : null;
    const filtered = [];
    for (const rawItem of msg.items) {
      if (!rawItem || !rawItem.url) continue;
      let item = rawItem;
      let cacheKey = item.url;
      if (isYouTubeVideoPlaybackUrl(item.url)) {
        const cleanUrl = normalizeYouTubeUrl(item.url);
        const meta = extractYouTubeMeta(cleanUrl, item.contentType || "");
        if (!meta || meta.isAd) continue;
        const sizeBytes = (item.sizeBytes && item.sizeBytes > 0) ? item.sizeBytes : meta.clen;
        item = Object.assign({}, item, {
          url: cleanUrl,
          sizeBytes: sizeBytes > 0 ? sizeBytes : -1,
          category: item.category || meta.category || "VIDEO",
          contentType: item.contentType || meta.mime || ""
        });
        cacheKey = meta.dedupeKey || cleanUrl;
      }
      if (isJunkUrl(item.url, item.category)) continue;
      const sz = item.sizeBytes || -1;
      if (item.category === "VIDEO" && sz > 0 && sz < MIN_VIDEO_BYTES) continue;
      if (item.category === "AUDIO" && sz > 0 && sz < MIN_AUDIO_BYTES) continue;
      if (item.category === "STREAM" || (item.category === "VIDEO" && sz >= MIN_VIDEO_BYTES)) {
        notifyTabLatestMedia(tabId, item, sender && sender.frameId);
      }
      if (isNewOrUpdated(cacheKey, sz)) {
        filtered.push(item);
      }
    }
    if (filtered.length > 0) {
      emitItems(tabUrl, tabTitle, filtered);
    }
  });

  // Real network-level interception via webRequest.onHeadersReceived
  if (browser.webRequest && browser.webRequest.onHeadersReceived) {
    browser.webRequest.onHeadersReceived.addListener(
      (details) => {
        try {
          if (!details || !details.url) return;
          if (details.statusCode >= 400) return;
          const url = details.url;
          if (url.startsWith("data:") || url.startsWith("blob:") || url.startsWith("moz-extension:")) return;

          const contentType = getHeader(details.responseHeaders, "content-type");
          const contentLenRaw = getHeader(details.responseHeaders, "content-length");
          const contentRange = getHeader(details.responseHeaders, "content-range");
          let sizeBytes = parseInt(contentLenRaw, 10);
          if (contentRange && contentRange.includes("/")) {
            const total = parseInt(contentRange.split("/").pop(), 10);
            if (!isNaN(total) && total > 0) sizeBytes = total;
          }
          const finalSize = isNaN(sizeBytes) ? -1 : sizeBytes;

          if (isYouTubeVideoPlaybackUrl(url)) {
            const ytEntry = buildYouTubeEntry(url, contentType, details, finalSize);
            if (!ytEntry) return;
            const pageUrl = resolveTabPageUrl(details);
            notifyTabLatestMedia(details.tabId, ytEntry, details.frameId);
            emitItems(pageUrl, ytEntry.title, [ytEntry]);
            return;
          }

          const category = inferFromMimeOrUrl(url, contentType);
          if (!category) return;
          if (isJunkUrl(url, category)) return;

          // Strictly reject videos smaller than 1 MB and tiny audio UI effects
          if (category === "VIDEO" && finalSize > 0 && finalSize < MIN_VIDEO_BYTES) {
            return;
          }
          if (category === "AUDIO" && finalSize > 0 && finalSize < MIN_AUDIO_BYTES) {
            return;
          }
          if (!isNewOrUpdated(url, finalSize)) return;

          const pageUrl = resolveTabPageUrl(details);
          const title = isYouTubeTimedTextUrl(url)
            ? `${resolveTabTitle(details, "YouTube")} - Subtitles`
            : filenameFromUrl(url, category);
          const entry = {
            url: url,
            title: title,
            category: category,
            contentType: contentType,
            sizeBytes: finalSize,
            resolution: "",
            durationSec: 0,
            thumbnailUrl: "",
            isDrm: false,
            language: "",
            label: ""
          };
          notifyTabLatestMedia(details.tabId, entry, details.frameId);
          emitItems(pageUrl, title, [entry]);
        } catch (_) {}
      },
      { urls: ["<all_urls>"] },
      ["responseHeaders"]
    );
  }

  // Secondary URL-pattern interception for streams, subtitles & YouTube videoplayback before headers
  if (browser.webRequest && browser.webRequest.onBeforeRequest) {
    browser.webRequest.onBeforeRequest.addListener(
      (details) => {
        try {
          if (!details || !details.url) return;
          const url = details.url;
          if (url.startsWith("data:") || url.startsWith("blob:") || url.startsWith("moz-extension:")) return;

          if (isYouTubeVideoPlaybackUrl(url)) {
            const meta = extractYouTubeMeta(url, "");
            // Only emit eagerly when clen= is already known (>= 1 MB for video); otherwise let onHeadersReceived inspect
            if (meta && !meta.isAd && meta.clen > 0) {
              const ytEntry = buildYouTubeEntry(url, meta.mime, details, meta.clen);
              if (ytEntry) {
                const pageUrl = resolveTabPageUrl(details);
                notifyTabLatestMedia(details.tabId, ytEntry, details.frameId);
                emitItems(pageUrl, ytEntry.title, [ytEntry]);
              }
            }
            return;
          }

          const category = inferFromMimeOrUrl(url, "");
          // Defer regular VIDEO items to onHeadersReceived so Content-Length >= 1 MB can be checked first
          if (category !== "STREAM" && category !== "SUBTITLE") return;
          if (isJunkUrl(url, category)) return;
          if (!isNewOrUpdated(url, -1)) return;

          const pageUrl = resolveTabPageUrl(details);
          const title = isYouTubeTimedTextUrl(url)
            ? `${resolveTabTitle(details, "YouTube")} - Subtitles`
            : filenameFromUrl(url, category);
          const entry = {
            url: url,
            title: title,
            category: category,
            contentType: "",
            sizeBytes: -1,
            resolution: "",
            durationSec: 0,
            thumbnailUrl: "",
            isDrm: false,
            language: "",
            label: ""
          };
          notifyTabLatestMedia(details.tabId, entry, details.frameId);
          emitItems(pageUrl, title, [entry]);
        } catch (_) {}
      },
      { urls: ["<all_urls>"] }
    );
  }

  connectNative();
})();
