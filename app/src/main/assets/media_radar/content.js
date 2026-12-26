(() => {
  if (window.__goatMediaRadarLoaded) return;
  window.__goatMediaRadarLoaded = true;

  const NATIVE_APP = "goat_media_radar";
  const MIN_VIDEO_BYTES = 1024 * 1024; // 1 MB strict minimum for videos
  const MIN_AUDIO_BYTES = 24 * 1024;
  const seenUrls = new Set();
  let lastPageHref = location.href;

  const VIDEO_RE = /\.(mp4|webm|m4v|mov)(\?|#|$)/i;
  const AUDIO_RE = /\.(mp3|m4a|aac|ogg|wav|flac)(\?|#|$)/i;
  const STREAM_RE = /\.(m3u8|mpd)(\?|#|$)/i;
  const SUB_RE = /\.(vtt|srt|ass|ssa|ttml)(\?|#|$)/i;
  const INLINE_URL_RE = /(?:https?:)?\/\/[A-Za-z0-9.-]+\.[A-Za-z]{2,}(?::\d+)?\/[^\s"'<>\\()]+?\.(?:mp4|webm|m4v|mov|mp3|m4a|aac|ogg|wav|flac|m3u8|mpd|vtt|srt|ass|ssa|ttml)(?![A-Za-z0-9_\/.-])(?:\?[^\s"'<>\\()]*)?/gi;
  const AD_DOMAIN_RE = /(?:^|\.)(doubleclick\.net|googlesyndication\.com|googleadservices\.com|google-analytics\.com|googletagmanager\.com|imasdk\.googleapis\.com|adservice\.google\.com|adsrvr\.org|adnxs(?:-simple)?\.com|advertising\.com|adform\.net|adroll\.com|pubmatic\.com|rubiconproject\.com|openx\.net|casalemedia\.com|criteo\.(?:com|net)|taboola\.com|outbrain\.com|mgid\.com|revcontent\.com|teads\.tv|spotxchange\.com|spotx\.tv|springserve\.com|tremorhub\.com|connatix\.com|aniview\.com|primis\.tech|exoclick\.com|exosrv\.com|trafficjunky\.net|trafficfactory\.biz|juicyads\.com|popads\.net|popcash\.net|propellerads\.com|vungle\.com|applovin\.com|adcolony\.com|tapjoy\.com|chartboost\.com|mopub\.com|inmobi\.com|ironsrc\.com|bidswitch\.net|smartadserver\.com|amazon-adsystem\.com|moatads\.com|adsafeprotected\.com|doubleverify\.com|innovid\.com|flashtalking\.com|serving-sys\.com|eyeblaster\.net|freewheel\.tv|fwmrm\.net|yieldmo\.com|33across\.com|gumgum\.com|kargo\.com|media\.net|sharethrough\.com|vidazoo\.com|playwire\.com|bidgear\.com|clickadu\.com|adsterra\.com|hilltopads\.com|a-ads\.com|2mdn\.net|adtechus\.com|admob\.com|realsrv\.com|magsrv\.com|adsco\.re|adspyglass\.com|scorecardresearch\.com|quantserve\.com|omtrdc\.net|demdex\.net|krxd\.net|adobedtm\.com|yandexadexchange\.net|ads\.yahoo\.com|ads\.twitter\.com|ads-api\.twitter\.com|an\.facebook\.com|tr\.facebook\.com|analytics\.tiktok\.com|hotjar\.com)$/i;
  const AD_SUBDOMAIN_RE = /^(ads|adserver|adservice|pagead|vast|vpaid|pixel|beacon|telemetry|analytics|tracking)\./i;
  const AD_PATH_RE = /\/(?:ads|ad|adserver|adsystem|advert|advertisement|advertisements|preroll|pre-roll|midroll|mid-roll|postroll|post-roll|vast|vpaid|ima|instream|outstream|bumper|creative|creatives|doubleclick|pagead|gampad|syndication|ad_break|adbreak|video-ad|videoad|ad-assets|beacon|telemetry|tracking|previews?|hover-previews?|storyboards?|sprites?)(?:\/|$|\?)/i;
  const JUNK_FILE_RE = /(?:^|[/_\-.])(?:preroll|pre-roll|midroll|mid-roll|postroll|post-roll|vast|vpaid|doubleclick|pagead|adsense|adbreak|ad_break|videoad|video_ad|ad_video|sponsored_ad|adunit|adcreative|bumper|commercial|blank|empty|spacer|pixel|dummy|placeholder|silent|loader|loading|spinner|thumb|thumbnail|hover|sprite|storyboard|scrub|banner|hero|bg|background)(?:\d*)?(?:$|[/_\-.])/i;
  const SEGMENT_FILE_RE = /^(?:init|seg|segment|chunk|frag|fragment)(?:[_-]?\d+)?(?:\.(?:mp4|m4v|m4s|m4a|ts|webm|aac))?$/i;
  const SEGMENT_EXT_RE = /\.(?:ts|m4s|m4f|cmfv|cmfa)$/i;
  const AD_QUERY_RE = /[?&](?:ad_type|adunit|ad_id|adid|vast_version|vpaid|preroll|gdfp_req|correlator|bytestart|byteend|adformat|ad_flags|oad)=/i;
  const AD_CONTAINER_SELECTOR = 'ins.adsbygoogle, .adsbygoogle, [data-ad], [data-ad-slot], [data-ad-unit], [data-sponsored], [class*="ad-container"], [class*="ad-wrapper"], [class*="ad-banner"], [class*="ad-slot"], [class*="ad-player"], [class*="video-ad"], [class*="preroll"], [class*="sponsored"], [id*="google_ads"], [id*="ad-container"], [id*="ad_container"], [id*="ad-slot"], [aria-label*="advertisement" i]';
  const DECORATIVE_CONTAINER_SELECTOR = 'header, nav, footer, [class*="hero-bg"], [class*="background-video"], [class*="bg-video"], [class*="video-bg"], [class*="hover-preview"], [class*="thumb-preview"], [class*="video-preview"]';
  const AD_TITLE_RE = /^(?:ad|ads|advertisement|sponsored|sponsored content|video ad|pre-?roll|mid-?roll|post-?roll|commercial|hover preview|preview clip|loading|spinner)$/i;

  const YT_CHUNK_PARAMS = new Set(['range', 'rn', 'rbuf', 'ump', 'sabr', 'alr']);
  const YT_ITAG_LABELS = {
    18: '360p MP4',
    22: '720p MP4',
    37: '1080p MP4',
    43: '360p WEBM',
    133: '240p MP4 (Video)',
    134: '360p MP4 (Video)',
    135: '480p MP4 (Video)',
    136: '720p MP4 (Video)',
    137: '1080p MP4 (Video)',
    139: '48k M4A Audio',
    140: '128k M4A Audio',
    141: '256k M4A Audio',
    160: '144p MP4 (Video)',
    242: '240p WEBM (Video)',
    243: '360p WEBM (Video)',
    244: '480p WEBM (Video)',
    247: '720p WEBM (Video)',
    248: '1080p WEBM (Video)',
    249: '50k OPUS Audio',
    250: '70k OPUS Audio',
    251: '160k OPUS Audio',
    271: '1440p WEBM (Video)',
    298: '720p60 MP4 (Video)',
    299: '1080p60 MP4 (Video)',
    313: '2160p WEBM (Video)',
    394: '144p AV1 (Video)',
    395: '240p AV1 (Video)',
    396: '360p AV1 (Video)',
    397: '480p AV1 (Video)',
    398: '720p AV1 (Video)',
    399: '1080p AV1 (Video)',
    400: '1440p AV1 (Video)',
    401: '2160p AV1 (Video)'
  };

  let useAppVideoPlayer = false;
  let latestTabMedia = null;
  let replacedVideoEl = null;
  let dismissedForPage = false;
  let syncRafPending = false;
  let lastSyncKey = "";

  function isYouTubeHost() {
    const h = (location.hostname || '').toLowerCase();
    return h === 'youtube.com' || h.endsWith('.youtube.com') || h === 'youtu.be' || h.includes('youtube-nocookie.com');
  }

  function isYouTubeVideoPlaybackUrl(rawUrl) {
    try {
      const u = new URL(rawUrl, location.href);
      const host = (u.hostname || '').toLowerCase();
      return (host.includes('googlevideo.com') || host.includes('youtube.com')) &&
        (u.pathname || '').toLowerCase().includes('/videoplayback');
    } catch (_) {
      return false;
    }
  }

  function normalizeYouTubeUrl(rawUrl) {
    if (!isYouTubeVideoPlaybackUrl(rawUrl)) return rawUrl;
    try {
      const u = new URL(rawUrl, location.href);
      YT_CHUNK_PARAMS.forEach((k) => u.searchParams.delete(k));
      u.hash = '';
      return u.toString();
    } catch (_) {
      return rawUrl;
    }
  }

  function parseYouTubePlaybackMeta(rawUrl) {
    try {
      const u = new URL(rawUrl, location.href);
      const mime = (u.searchParams.get('mime') || '').toLowerCase();
      const clenRaw = parseInt(u.searchParams.get('clen') || '', 10);
      const clen = !isNaN(clenRaw) && clenRaw > 0 ? clenRaw : -1;
      const itag = parseInt(u.searchParams.get('itag') || '', 10);
      const source = (u.searchParams.get('source') || '').toLowerCase();
      const isAd = source.includes('yt_ad') ||
        u.searchParams.has('adformat') ||
        u.searchParams.has('oad') ||
        u.searchParams.has('ad_flags');
      let category = null;
      // YouTube sometimes omits the mime query parameter from resource URLs.
      // Use itag as a fallback for both audio-only and video streams.
      const audioItags = new Set([139, 140, 141, 171, 172, 249, 250, 251, 256, 258, 335, 336]);
      const videoItags = new Set([18, 22, 37, 38, 43, 92, 93, 94, 95, 96, 133, 134, 135, 136, 137, 160, 242, 243, 244, 247, 248, 271, 298, 299, 313, 394, 395, 396, 397, 398, 399, 400, 401]);
      if (mime.includes('mpegurl') || mime.includes('dash+xml')) category = 'STREAM';
      else if (mime.startsWith('audio/') || audioItags.has(itag)) category = 'AUDIO';
      else if (mime.startsWith('video/') || videoItags.has(itag)) category = 'VIDEO';
      // Unknown YouTube playback requests are not assumed to be videos:
      // they may be telemetry, manifests, or new audio-only formats.
      else return null;
      const label = (!isNaN(itag) && YT_ITAG_LABELS[itag]) ||
        (mime.includes('video/mp4') ? 'MP4' :
         mime.includes('video/webm') ? 'WEBM' :
         mime.includes('audio/mp4') ? 'M4A Audio' :
         mime.includes('audio/webm') ? 'OPUS Audio' : 'Video');
      return { mime, clen, itag, isAd, category, label };
    } catch (_) {
      return null;
    }
  }

  function isJunkUrl(rawUrl, category) {
    try {
      const lowered = (rawUrl || '').trim().toLowerCase();
      if (!lowered || lowered.startsWith('data:') || lowered.startsWith('blob:')) return true;
      const parsed = new URL(rawUrl, location.href);
      const host = (parsed.hostname || '').toLowerCase();
      if (AD_DOMAIN_RE.test(host) || AD_SUBDOMAIN_RE.test(host)) return true;
      if (category === 'SUBTITLE') return false;
      const path = parsed.pathname || '';
      if (AD_PATH_RE.test(path)) return true;
      if (AD_QUERY_RE.test(parsed.search || '')) return true;
      if (isYouTubeVideoPlaybackUrl(rawUrl)) {
        const meta = parseYouTubePlaybackMeta(rawUrl);
        if (meta && meta.isAd) return true;
        return false;
      }
      const last = path.split('/').pop() || '';
      if (last && (SEGMENT_EXT_RE.test(last) || SEGMENT_FILE_RE.test(last) || JUNK_FILE_RE.test(last))) return true;
      return false;
    } catch (_) {
      return false;
    }
  }

  function isJunkVideoElement(video) {
    try {
      if (video.closest && video.closest(AD_CONTAINER_SELECTOR)) return true;
      const label = (video.getAttribute('title') || video.getAttribute('aria-label') || '').trim();
      if (label && AD_TITLE_RE.test(label)) return true;
      if (video.videoWidth > 0 && video.videoHeight > 0) {
        const shortSide = Math.min(video.videoWidth, video.videoHeight);
        const longSide = Math.max(video.videoWidth, video.videoHeight);
        if (shortSide < 120 || longSide < 240) return true;
      }
      const duration = Number.isFinite(video.duration) ? video.duration : 0;
      if (duration > 0 && duration <= 3) return true;
      const isDecorative = video.autoplay && video.muted && video.loop && !video.controls;
      if (isDecorative) {
        if (video.getAttribute('aria-hidden') === 'true' || video.getAttribute('role') === 'presentation') return true;
        if (duration > 0 && duration <= 12) return true;
        if (video.clientWidth > 0 && (video.clientWidth < 260 || video.clientHeight < 150)) return true;
        if (video.closest && video.closest(DECORATIVE_CONTAINER_SELECTOR)) return true;
      }
      return false;
    } catch (_) {
      return false;
    }
  }

  function isJunkAudioElement(audio) {
    try {
      if (audio.closest && audio.closest(AD_CONTAINER_SELECTOR)) return true;
      const label = (audio.getAttribute('title') || audio.getAttribute('aria-label') || '').trim();
      if (label && AD_TITLE_RE.test(label)) return true;
      const duration = Number.isFinite(audio.duration) ? audio.duration : 0;
      if (duration > 0 && duration <= 3) return true;
      return false;
    } catch (_) {
      return false;
    }
  }

  function toAbsUrl(raw) {
    if (!raw || raw.startsWith('data:')) return '';
    try {
      const cleaned = raw.replace(/\\\//g, '/').replace(/\\u0026/g, '&').replace(/&amp;/g, '&').trim();
      return new URL(cleaned, document.baseURI || location.href).href;
    } catch (_) {
      return '';
    }
  }

  function detectCategory(url) {
    if (!url || url.startsWith('blob:')) return null;
    if (isYouTubeVideoPlaybackUrl(url)) {
      const meta = parseYouTubePlaybackMeta(url);
      return meta && !meta.isAd ? meta.category : null;
    }
    if (STREAM_RE.test(url)) return 'STREAM';
    if (VIDEO_RE.test(url)) return 'VIDEO';
    if (AUDIO_RE.test(url)) return 'AUDIO';
    if (SUB_RE.test(url)) return 'SUBTITLE';
    return null;
  }

  function sendToNative(payload) {
    try {
      browser.runtime.sendMessage(payload).catch(() => {});
    } catch (_) {}
    try {
      browser.runtime.sendNativeMessage(NATIVE_APP, payload).catch(() => {});
    } catch (_) {}
  }

  function sendItems(items) {
    if (!items || !items.length) return;
    sendToNative({
      type: 'MEDIA_DETECTED',
      pageUrl: location.href,
      pageTitle: (document.title || location.hostname).replace(/\s*-\s*YouTube$/i, '').trim(),
      items: items
    });
  }

  function notifyReady() {
    const ready = { type: 'RADAR_READY', version: '1.4.0', pageUrl: location.href };
    sendToNative(ready);
  }

  // ---- Balanced JSON extractor for YouTube ytInitialPlayerResponse ----

  function extractBalancedJson(source, startIndex) {
    if (startIndex < 0 || startIndex >= source.length || source[startIndex] !== '{') return null;
    let depth = 0;
    let inString = false;
    let escaped = false;
    const limit = Math.min(source.length, startIndex + 600000);
    for (let i = startIndex; i < limit; i++) {
      const c = source[i];
      if (escaped) { escaped = false; continue; }
      if (c === '\\' && inString) { escaped = true; continue; }
      if (c === '"') { inString = !inString; continue; }
      if (inString) continue;
      if (c === '{') depth++;
      else if (c === '}') {
        depth--;
        if (depth === 0) return source.slice(startIndex, i + 1);
      }
    }
    return null;
  }

  function collectYouTubeFromPlayerObj(playerResp, pushItem) {
    if (!playerResp || !playerResp.streamingData) return;
    const details = playerResp.videoDetails || {};
    const baseTitle = (details.title || document.title || 'YouTube Video')
      .replace(/\s*-\s*YouTube$/i, '').trim().slice(0, 80);
    const defaultDuration = parseInt(details.lengthSeconds || '0', 10) || 0;
    let thumbnailUrl = '';
    try {
      const thumbs = (details.thumbnail && details.thumbnail.thumbnails) || [];
      let bestW = -1;
      for (const t of thumbs) {
        if (t && t.url && (t.width || 0) >= bestW) {
          bestW = t.width || 0;
          thumbnailUrl = t.url;
        }
      }
    } catch (_) {}

    const sd = playerResp.streamingData;
    if (sd.hlsManifestUrl && /^https?:\/\//i.test(sd.hlsManifestUrl)) {
      pushItem({
        url: sd.hlsManifestUrl,
        title: `${baseTitle} (HLS Stream)`,
        category: 'STREAM',
        contentType: 'application/x-mpegURL',
        sizeBytes: -1,
        resolution: '',
        durationSec: defaultDuration,
        thumbnailUrl: thumbnailUrl,
        isDrm: false,
        language: '',
        label: 'M3U8'
      });
    }
    if (sd.dashManifestUrl && /^https?:\/\//i.test(sd.dashManifestUrl)) {
      pushItem({
        url: sd.dashManifestUrl,
        title: `${baseTitle} (DASH Stream)`,
        category: 'STREAM',
        contentType: 'application/dash+xml',
        sizeBytes: -1,
        resolution: '',
        durationSec: defaultDuration,
        thumbnailUrl: thumbnailUrl,
        isDrm: false,
        language: '',
        label: 'DASH'
      });
    }

    const processFormats = (arr, isAdaptive) => {
      if (!Array.isArray(arr)) return;
      for (const f of arr) {
        if (!f || !f.url || !/^https?:\/\//i.test(f.url)) continue;
        const cleanUrl = normalizeYouTubeUrl(f.url);
        const meta = parseYouTubePlaybackMeta(cleanUrl);
        if (meta && meta.isAd) continue;
        const rawMime = f.mimeType || (meta ? meta.mime : '') || '';
        const mimeBase = rawMime.split(';')[0].trim().toLowerCase();
        const itag = meta ? meta.itag : parseInt((new URL(cleanUrl)).searchParams.get('itag') || '', 10);
        const audioItags = new Set([139, 140, 141, 171, 172, 249, 250, 251, 256, 258, 335, 336]);
        const videoItags = new Set([18, 22, 37, 38, 43, 92, 93, 94, 95, 96, 133, 134, 135, 136, 137, 160, 242, 243, 244, 247, 248, 271, 298, 299, 313, 394, 395, 396, 397, 398, 399, 400, 401]);
        const category = mimeBase.startsWith('audio/') || audioItags.has(itag)
          ? 'AUDIO'
          : (mimeBase.startsWith('video/') || videoItags.has(itag) ? 'VIDEO' : null);
        if (!category) continue;
        const parsedLen = parseInt(f.contentLength || '', 10);
        const sizeBytes = (!isNaN(parsedLen) && parsedLen > 0) ? parsedLen : (meta && meta.clen > 0 ? meta.clen : -1);
        if (category === 'VIDEO' && sizeBytes > 0 && sizeBytes < MIN_VIDEO_BYTES) continue;
        if (category === 'AUDIO' && sizeBytes > 0 && sizeBytes < MIN_AUDIO_BYTES) continue;
        const durMs = parseInt(f.approxDurationMs || '0', 10);
        const durationSec = durMs > 0 ? Math.round(durMs / 1000) : defaultDuration;
        const res = (f.width && f.height) ? `${f.width}x${f.height}` : '';
        const fmtTag = mimeBase.includes('webm') ? 'WEBM' : (mimeBase.includes('audio/mp4') ? 'M4A' : 'MP4');
        const qLabel = f.qualityLabel || '';
        const suffix = category === 'AUDIO'
          ? ((meta && meta.label) || `${fmtTag} Audio`)
          : (qLabel ? `${qLabel} ${fmtTag}${isAdaptive ? ' (Video)' : ''}` : ((meta && meta.label) || fmtTag));
        pushItem({
          url: cleanUrl,
          title: `${baseTitle} [${suffix}]`,
          category: category,
          contentType: mimeBase,
          sizeBytes: sizeBytes,
          resolution: res,
          durationSec: durationSec,
          thumbnailUrl: thumbnailUrl,
          isDrm: false,
          language: '',
          label: suffix
        });
      }
    };

    // Progressive (audio+video combined) first, then adaptive streams
    processFormats(sd.formats, false);
    processFormats(sd.adaptiveFormats, true);

    try {
      const tracks = playerResp.captions &&
        playerResp.captions.playerCaptionsTracklistRenderer &&
        playerResp.captions.playerCaptionsTracklistRenderer.captionTracks;
      if (Array.isArray(tracks)) {
        for (const tr of tracks) {
          if (!tr || !tr.baseUrl || !/^https?:\/\//i.test(tr.baseUrl)) continue;
          const vttUrl = tr.baseUrl.includes('fmt=') ? tr.baseUrl : `${tr.baseUrl}&fmt=vtt`;
          const lang = tr.languageCode || 'und';
          const label = (tr.name && (tr.name.simpleText || (tr.name.runs && tr.name.runs[0] && tr.name.runs[0].text))) || lang;
          pushItem({
            url: vttUrl,
            title: `${baseTitle} - ${label}`,
            category: 'SUBTITLE',
            contentType: 'text/vtt',
            sizeBytes: -1,
            resolution: '',
            durationSec: 0,
            thumbnailUrl: '',
            isDrm: false,
            language: lang,
            label: label
          });
        }
      }
    } catch (_) {}
  }

  function scanYouTubePlayerResponse(pushItem) {
    if (!isYouTubeHost()) return;
    // 1. Live JS object via GeckoView wrappedJSObject (when available)
    try {
      const pageWin = window.wrappedJSObject || window;
      const liveResp = pageWin.ytInitialPlayerResponse;
      if (liveResp && liveResp.streamingData) {
        const currentVid = new URL(location.href).searchParams.get('v') || '';
        const respVid = (liveResp.videoDetails && liveResp.videoDetails.videoId) || '';
        if (!currentVid || !respVid || currentVid === respVid) {
          collectYouTubeFromPlayerObj(liveResp, pushItem);
        }
      }
    } catch (_) {}

    // 2. Fallback: parse inline <script> tags
    try {
      const markers = [
        'var ytInitialPlayerResponse = ',
        'window["ytInitialPlayerResponse"] = ',
        "window['ytInitialPlayerResponse'] = ",
        'ytInitialPlayerResponse = '
      ];
      const scripts = document.querySelectorAll('script');
      for (const s of scripts) {
        const text = s.textContent || '';
        if (!text.includes('streamingData')) continue;
        for (const marker of markers) {
          const idx = text.indexOf(marker);
          if (idx < 0) continue;
          const objStart = text.indexOf('{', idx + marker.length);
          if (objStart < 0) continue;
          const jsonStr = extractBalancedJson(text, objStart);
          if (!jsonStr) continue;
          try {
            const parsed = JSON.parse(jsonStr);
            if (parsed && parsed.streamingData) {
              collectYouTubeFromPlayerObj(parsed, pushItem);
            }
          } catch (_) {}
        }
      }
    } catch (_) {}
  }

  // ---- In-Place App Video Player Replacement ----

  function getDirectPlayableUrl(video) {
    // Encrypted Media Extensions (Widevine/FairPlay) cannot be handed to the
    // generic ExoPlayer replacement. Leave protected playback with the site.
    try { if (video.mediaKeys) return null; } catch (_) {}
    const candidates = [];
    if (video.currentSrc) candidates.push(video.currentSrc);
    if (video.getAttribute('src')) candidates.push(video.getAttribute('src'));
    if (video.getAttribute('data-src')) candidates.push(video.getAttribute('data-src'));
    video.querySelectorAll('source').forEach((s) => {
      if (s.getAttribute('src')) candidates.push(s.getAttribute('src'));
      if (s.getAttribute('data-src')) candidates.push(s.getAttribute('data-src'));
    });
    for (const raw of candidates) {
      const abs = toAbsUrl(raw);
      if (!abs || !/^https?:\/\//i.test(abs)) continue;
      const cat = STREAM_RE.test(abs) ? 'STREAM' : 'VIDEO';
      if (!isJunkUrl(abs, cat)) return { url: abs, category: cat };
    }

    // Many real players use MediaSource Extensions: the <video> element exposes
    // only a blob: URL, while the actual HLS/DASH/progressive request is observed
    // by the extension background script. Reuse that page-scoped media request
    // rather than handing the blob: URL to ExoPlayer (which cannot open it).
    if (latestTabMedia && latestTabMedia.url &&
        /^https?:\/\//i.test(latestTabMedia.url)) {
      const fallbackUrl = latestTabMedia.url;
      const fallbackCategory = latestTabMedia.category === 'STREAM' ? 'STREAM' : 'VIDEO';
      if (!isJunkUrl(fallbackUrl, fallbackCategory)) {
        return { url: fallbackUrl, category: fallbackCategory };
      }
    }
    return null;
  }

  function restoreSiteVideo() {
    if (replacedVideoEl) {
      try {
        const shouldResume = replacedVideoEl.dataset.goatPrevPaused === '0';
        replacedVideoEl.style.visibility = replacedVideoEl.dataset.goatPrevVis || '';
        replacedVideoEl.muted = replacedVideoEl.dataset.goatPrevMuted === '1';
        delete replacedVideoEl.dataset.goatReplaced;
        delete replacedVideoEl.dataset.goatPrevVis;
        delete replacedVideoEl.dataset.goatPrevMuted;
        delete replacedVideoEl.dataset.goatPrevPaused;
        if (shouldResume) {
          const resumePromise = replacedVideoEl.play();
          if (resumePromise && typeof resumePromise.catch === 'function') resumePromise.catch(() => {});
        }
      } catch (_) {}
      replacedVideoEl = null;
    }
    if (lastSyncKey !== 'CLOSED') {
      lastSyncKey = 'CLOSED';
      sendToNative({ type: 'INLINE_PLAYER_CLOSE', pageUrl: location.href });
    }
  }

  // A site's own ad in its main player. Short videos only, so a film is never treated as one.
  const AD_PLAYING_SELECTOR = '[class*="ad-playing"],[class*="ad-showing"],[class*="ads-playing"],[class*="preroll"],' +
    '[class*="pre-roll"],[class*="vast-"],[class*="video-ad"],[class*="ad-roll"],[class*="adroll"],' +
    '[class*="vjs-ad"],[class*="jw-flag-ads"]';
  let skippedAdUrl = '';

  function findSkipButton(video) {
    let box = video.parentElement;
    for (let depth = 0; box && box !== document.body && depth < 4; depth++, box = box.parentElement) {
      for (const el of box.querySelectorAll('button,a,div,span')) {
        const name = (el.getAttribute('class') || '') + ' ' + (el.id || '');
        const text = (el.textContent || '').trim();
        if (/skip[-_]?ad|ad[-_]?skip|vast[-_]?skip|videoads?[-_]?skip/i.test(name) ||
          (text.length < 30 && /^skip\s*(this\s*)?(ad|video)\b/i.test(text))) return el;
      }
    }
    return null;
  }

  function adMedia(video) {
    const url = video.currentSrc || video.getAttribute('src') || '';
    if (!/^https?:/i.test(url)) return null;
    const length = video.duration;
    if (!Number.isFinite(length) || length <= 3 || length > 120) return null;
    if (video.getBoundingClientRect().width < window.innerWidth * 0.6) return null;
    let adHost = false;
    try {
      const host = new URL(url).hostname;
      adHost = AD_DOMAIN_RE.test(host) || /^(ads?|adserver|vast|preroll)\d*\./i.test(host);
    } catch (_) {}
    if (!adHost && !video.closest(AD_PLAYING_SELECTOR) && !findSkipButton(video)) return null;
    return { url: url, category: STREAM_RE.test(url) ? 'STREAM' : 'VIDEO', isAd: true };
  }

  // Ends the ad on the page too, so the site goes on to its real video.
  function skipSiteAd() {
    const video = replacedVideoEl;
    if (!video) return;
    skippedAdUrl = video.currentSrc || video.getAttribute('src') || '';
    const button = findSkipButton(video);
    restoreSiteVideo();
    try {
      video.muted = true;
      if (button) button.click();
      else if (Number.isFinite(video.duration)) video.currentTime = Math.max(0, video.duration - 0.1);
      const playing = video.play();
      if (playing && typeof playing.catch === 'function') playing.catch(() => {});
    } catch (_) {}
    setTimeout(scheduleInlineSync, 1500);
  }

  function findBestPlayerVideo() {
    // Keep tracking the video already owned by the app player even after it scrolls
    // outside the viewport. This is what lets the player dock instead of disappearing.
    if (replacedVideoEl && replacedVideoEl.isConnected &&
      (adMedia(replacedVideoEl) || !isJunkVideoElement(replacedVideoEl))) {
      const rect = replacedVideoEl.getBoundingClientRect();
      const media = adMedia(replacedVideoEl) || getDirectPlayableUrl(replacedVideoEl);
      if (media) return { video: replacedVideoEl, rect: rect, media: media };
    }
    const videos = Array.from(document.querySelectorAll('video'));
    let best = null;
    let bestArea = 0;
    for (const v of videos) {
      // The ad just skipped is left to the site until its video changes.
      if (skippedAdUrl && (v.currentSrc || v.getAttribute('src')) === skippedAdUrl) continue;
      const ad = adMedia(v);
      if (!ad && isJunkVideoElement(v)) continue;
      const rect = v.getBoundingClientRect();
      // Include compact and portrait players; the previous 180x110 gate
      // skipped many mobile layouts and embedded players.
      if (rect.width < 120 || rect.height < 80) continue;
      if (rect.bottom <= 20 || rect.top >= window.innerHeight - 20) continue;
      const media = ad || getDirectPlayableUrl(v);
      if (!media) continue;
      const area = rect.width * rect.height;
      if (area > bestArea) {
        bestArea = area;
        best = { video: v, rect: rect, media: media };
      }
    }
    return best;
  }

  function syncInlinePlayer() {
    syncRafPending = false;
    if (!useAppVideoPlayer || dismissedForPage) {
      restoreSiteVideo();
      return;
    }
    const match = findBestPlayerVideo();
    if (!match) {
      restoreSiteVideo();
      return;
    }
    const { video, rect, media } = match;
    if (replacedVideoEl && replacedVideoEl !== video) {
      restoreSiteVideo();
    }
    if (!video.dataset.goatReplaced) {
      video.dataset.goatPrevVis = video.style.visibility || '';
      video.dataset.goatPrevMuted = video.muted ? '1' : '0';
      video.dataset.goatPrevPaused = video.paused ? '1' : '0';
      video.dataset.goatReplaced = '1';
    }
    try {
      if (!video.paused) video.pause();
      video.muted = true;
      video.style.visibility = 'hidden';
    } catch (_) {}
    replacedVideoEl = video;

    const vw = window.innerWidth || document.documentElement.clientWidth || 1;
    const vh = window.innerHeight || document.documentElement.clientHeight || 1;
    const title = (video.getAttribute('title') || video.getAttribute('aria-label') || document.title || 'Video').slice(0, 96);
    const fmt = STREAM_RE.test(media.url) ? (media.url.toLowerCase().includes('.mpd') ? 'DASH' : 'M3U8') : 'MP4';

    const isInViewport = rect.bottom > 0 && rect.top < vh && rect.right > 0 && rect.left < vw;
    const videoAspect = video.videoWidth > 0 && video.videoHeight > 0
      ? video.videoWidth / video.videoHeight
      : 16 / 9;
    // When the source video scrolls away, keep a compact, visible dock at bottom-right.
    const dockWidth = 0.42;
    const dockHeight = Math.max(0.12, Math.min(0.46, (dockWidth * vw / videoAspect) / vh));
    const payload = {
      type: 'INLINE_PLAYER_SYNC',
      active: true,
      isAd: Boolean(media.isAd),
      url: media.url,
      title: title,
      category: media.category,
      formatLabel: fmt,
      pageUrl: location.href,
      leftRatio: isInViewport ? Math.max(0, Math.min(1, rect.left / vw)) : 0.56,
      topRatio: isInViewport ? Math.max(0, Math.min(1, rect.top / vh)) : Math.max(0.02, 0.98 - dockHeight),
      widthRatio: isInViewport ? Math.max(0.05, Math.min(1.0, rect.width / vw)) : dockWidth,
      heightRatio: isInViewport ? Math.max(0.05, Math.min(1.0, rect.height / vh)) : dockHeight
    };

    const key = [
      payload.url,
      payload.isAd,
      Math.round(payload.leftRatio * 500),
      Math.round(payload.topRatio * 500),
      Math.round(payload.widthRatio * 500),
      Math.round(payload.heightRatio * 500)
    ].join('|');

    if (key !== lastSyncKey) {
      lastSyncKey = key;
      sendToNative(payload);
    }
  }

  function scheduleInlineSync() {
    if (!useAppVideoPlayer || syncRafPending) return;
    syncRafPending = true;
    requestAnimationFrame(syncInlinePlayer);
  }

  // A page can expose its real media only after its player initializes. Run a
  // short burst of scans after navigation instead of relying on one page-stop scan.
  function scheduleBurstScans() {
    [250, 700, 1400, 2800, 5200, 9000, 15000].forEach((delay) => {
      setTimeout(() => scan(), delay);
    });
  }

  function handlePossibleSpaNavigation() {
    if (location.href !== lastPageHref) {
      lastPageHref = location.href;
      seenUrls.clear();
      latestTabMedia = null;
      dismissedForPage = false;
      restoreSiteVideo();
      scheduleBurstScans();
    }
  }

  // Players keep their list of qualities in the page, long before any of them is played.
  const HEIGHTS = [144, 240, 360, 480, 720, 1080, 1440, 2160];
  // Some players only hold a link to the list; the list itself is fetched when needed.
  const listCache = new Map();
  function fetchList(url) {
    if (!listCache.has(url)) {
      const get = typeof content !== 'undefined' && content.fetch ? content.fetch : fetch;
      listCache.set(url, Promise.resolve()
        .then(() => get(url, { credentials: 'include' }))
        .then((response) => response.text())
        .then((text) => (text.length < 300000 ? JSON.parse(text) : []))
        .then((list) => (Array.isArray(list) ? list : []))
        .catch(() => []));
    }
    return listCache.get(url);
  }

  function isListLink(raw, entry) {
    const url = toAbsUrl(raw);
    if (!url || STREAM_RE.test(url) || VIDEO_RE.test(url)) return false;
    try {
      if (new URL(url).origin !== location.origin) return false;
    } catch (_) { return false; }
    return /["']remote["']\s*:\s*true/.test(entry) || /get_media|\/media\/(hls|mp4)/.test(url);
  }

  async function pageQualities() {
    const found = new Map();
    const lists = new Set();
    const add = (height, raw) => {
      const url = toAbsUrl(raw);
      if (!HEIGHTS.includes(height) || !url || !/^https?:/i.test(url)) return;
      const category = STREAM_RE.test(url) ? 'STREAM' : (VIDEO_RE.test(url) ? 'VIDEO' : null);
      // A stream wins over a file of the same size.
      if (category && (!found.has(height) || category === 'STREAM')) found.set(height, { url, category });
    };
    document.querySelectorAll('video source[src]').forEach((source) => {
      const text = source.getAttribute('size') || source.getAttribute('res') ||
        source.getAttribute('label') || source.getAttribute('data-quality') || '';
      add(parseInt(text, 10), source.getAttribute('src'));
    });
    for (const script of document.querySelectorAll('script')) {
      let text = script.textContent || '';
      if (text.length > 1500000 || !/quality|label|videoUrl|\d{3,4}p/.test(text)) continue;
      text = text.replace(/\\\//g, '/').replace(/\\u0026/g, '&');
      // The {"720p": "link"} form.
      for (const pair of text.matchAll(/["'](\d{3,4})p["']\s*:\s*["']((?:https?:)?\/\/[^"']+)["']/g)) {
        add(Number(pair[1]), pair[2]);
      }
      // Objects nested inside an entry would cut it in two.
      text = text.replace(/:\s*\{[^{}]*\}/g, ':0');
      for (const entry of text.match(/\{[^{}]{10,3000}\}/g) || []) {
        const quality = /["']?(?:quality|label|res)["']?\s*:\s*["']?(\d{3,4})[pP]?["']?\s*[,}]/.exec(entry);
        const link = /["']?(?:videoUrl|src|file|url)["']?\s*:\s*["']((?:https?:)?\/\/[^"']+|\/[^"']+)["']/.exec(entry);
        if (!link) continue;
        if (quality) add(Number(quality[1]), link[1]);
        else if (lists.size < 4 && isListLink(link[1], entry)) lists.add(toAbsUrl(link[1]));
      }
    }
    for (const list of lists) {
      for (const item of await fetchList(list)) {
        if (item && typeof item.videoUrl === 'string') add(parseInt(item.quality, 10), item.videoUrl);
      }
    }
    // One entry is not a quality list.
    if (found.size < 2) return [];
    return [...found].map(([height, item]) => ({
      url: item.url,
      title: document.title || location.hostname,
      category: item.category,
      contentType: '',
      sizeBytes: -1,
      resolution: height + 'p',
      durationSec: 0,
      thumbnailUrl: '',
      isDrm: false,
      language: '',
      label: height + 'p quality'
    }));
  }

  let sentQualities = '';
  async function sendPageQualities() {
    const page = location.href;
    const items = await pageQualities();
    const key = page + items.map((item) => item.url).join(' ');
    if (!items.length || page !== location.href || key === sentQualities) return;
    sentQualities = key;
    sendItems(items);
  }

  function scan() {
    sendPageQualities().catch(() => {});
    handlePossibleSpaNavigation();
    const batch = [];
    const pushItem = (item) => {
      if (!item || !item.url || seenUrls.has(item.url)) return;
      if (isJunkUrl(item.url, item.category)) return;
      if (item.title && AD_TITLE_RE.test(item.title.trim())) return;
      if (item.category === 'VIDEO' && item.sizeBytes > 0 && item.sizeBytes < MIN_VIDEO_BYTES) return;
      if (item.category === 'AUDIO' && item.sizeBytes > 0 && item.sizeBytes < MIN_AUDIO_BYTES) return;
      seenUrls.add(item.url);
      batch.push(item);
    };

    // 0. YouTube ytInitialPlayerResponse (direct formats, HLS/DASH, captions)
    scanYouTubePlayerResponse(pushItem);

    try {
      document.querySelectorAll('video').forEach((video) => {
        if (isJunkVideoElement(video)) return;
        const isDrm = Boolean(video.mediaKeys);
        const durationSec = Number.isFinite(video.duration) ? Math.round(video.duration) : 0;
        const resolution = video.videoWidth && video.videoHeight ? `${video.videoWidth}x${video.videoHeight}` : '';
        const poster = toAbsUrl(video.getAttribute('poster') || '');
        const title = video.getAttribute('title') || video.getAttribute('aria-label') || document.title || 'Video';

        const srcs = [];
        if (video.currentSrc) srcs.push(video.currentSrc);
        if (video.getAttribute('src')) srcs.push(video.getAttribute('src'));
        if (video.getAttribute('data-src')) srcs.push(video.getAttribute('data-src'));
        video.querySelectorAll('source').forEach((s) => {
          if (s.getAttribute('src')) srcs.push(s.getAttribute('src'));
          if (s.getAttribute('data-src')) srcs.push(s.getAttribute('data-src'));
        });

        srcs.forEach((raw) => {
          const url = toAbsUrl(raw);
          if (!url || url.startsWith('blob:')) return;
          pushItem({
            url: url,
            title: title,
            category: STREAM_RE.test(url) ? 'STREAM' : 'VIDEO',
            contentType: '',
            sizeBytes: -1,
            resolution: resolution,
            durationSec: durationSec,
            thumbnailUrl: poster,
            isDrm: isDrm,
            language: '',
            label: ''
          });
        });

        video.querySelectorAll('track').forEach((track) => {
          const tUrl = toAbsUrl(track.getAttribute('src') || '');
          if (!tUrl) return;
          pushItem({
            url: tUrl,
            title: track.getAttribute('label') || track.getAttribute('srclang') || 'Subtitle',
            category: 'SUBTITLE',
            contentType: '',
            sizeBytes: -1,
            resolution: '',
            durationSec: 0,
            thumbnailUrl: '',
            isDrm: false,
            language: track.getAttribute('srclang') || 'und',
            label: track.getAttribute('label') || ''
          });
        });
      });

      document.querySelectorAll('audio').forEach((audio) => {
        if (isJunkAudioElement(audio)) return;
        const isDrm = Boolean(audio.mediaKeys);
        const durationSec = Number.isFinite(audio.duration) ? Math.round(audio.duration) : 0;
        const title = audio.getAttribute('title') || audio.getAttribute('aria-label') || document.title || 'Audio';
        const srcs = [];
        if (audio.currentSrc) srcs.push(audio.currentSrc);
        if (audio.getAttribute('src')) srcs.push(audio.getAttribute('src'));
        audio.querySelectorAll('source').forEach((s) => {
          if (s.getAttribute('src')) srcs.push(s.getAttribute('src'));
        });
        srcs.forEach((raw) => {
          const url = toAbsUrl(raw);
          if (!url || url.startsWith('blob:')) return;
          pushItem({
            url: url,
            title: title,
            category: STREAM_RE.test(url) ? 'STREAM' : 'AUDIO',
            contentType: '',
            sizeBytes: -1,
            resolution: '',
            durationSec: durationSec,
            thumbnailUrl: '',
            isDrm: isDrm,
            language: '',
            label: ''
          });
        });
      });

      document.querySelectorAll('meta[property^="og:video"], meta[property^="og:audio"], meta[name="twitter:player:stream"]').forEach((meta) => {
        const url = toAbsUrl(meta.getAttribute('content') || '');
        const cat = detectCategory(url);
        if (cat) {
          pushItem({
            url: url,
            title: document.title || url.split('/').pop()?.split('?')[0] || cat,
            category: cat,
            contentType: '',
            sizeBytes: -1,
            resolution: '',
            durationSec: 0,
            thumbnailUrl: '',
            isDrm: false,
            language: '',
            label: ''
          });
        }
      });

      document.querySelectorAll('a[href]').forEach((a) => {
        const url = toAbsUrl(a.getAttribute('href') || '');
        const cat = detectCategory(url);
        if (cat) {
          pushItem({
            url: url,
            title: (a.textContent || '').trim().slice(0, 64) || url.split('/').pop()?.split('?')[0] || cat,
            category: cat,
            contentType: '',
            sizeBytes: -1,
            resolution: '',
            durationSec: 0,
            thumbnailUrl: '',
            isDrm: false,
            language: '',
            label: ''
          });
        }
      });

      const entries = performance.getEntriesByType('resource') || [];
      entries.forEach((entry) => {
        const rawUrl = toAbsUrl(entry.name);
        if (!rawUrl) return;
        if (isYouTubeVideoPlaybackUrl(rawUrl)) {
          const cleanUrl = normalizeYouTubeUrl(rawUrl);
          const meta = parseYouTubePlaybackMeta(cleanUrl);
          if (!meta || meta.isAd || !meta.category) return;
          const sz = meta.clen > 0 ? meta.clen : -1;
          if (meta.category === 'VIDEO' && sz > 0 && sz < MIN_VIDEO_BYTES) return;
          const cleanTitle = (document.title || 'YouTube Video').replace(/\s*-\s*YouTube$/i, '').trim();
          pushItem({
            url: cleanUrl,
            title: `${cleanTitle} [${meta.label}]`,
            category: meta.category,
            contentType: meta.mime,
            sizeBytes: sz,
            resolution: '',
            durationSec: 0,
            thumbnailUrl: '',
            isDrm: false,
            language: '',
            label: meta.label
          });
          return;
        }
        const cat = detectCategory(rawUrl);
        if (cat) {
          const sz = entry.encodedBodySize > 0 ? entry.encodedBodySize : -1;
          if (cat === 'VIDEO' && sz > 0 && sz < MIN_VIDEO_BYTES) return;
          pushItem({
            url: rawUrl,
            title: rawUrl.split('/').pop()?.split('?')[0] || document.title || cat,
            category: cat,
            contentType: '',
            sizeBytes: sz,
            resolution: '',
            durationSec: 0,
            thumbnailUrl: '',
            isDrm: false,
            language: '',
            label: ''
          });
        }
      });

      const scripts = document.querySelectorAll('script');
      let scannedChars = 0;
      for (const s of scripts) {
        if (scannedChars > 350000) break;
        const text = s.textContent || '';
        if (!text || text.length < 16) continue;
        scannedChars += text.length;
        const unescaped = text.replace(/\\\//g, '/').replace(/\\u0026/g, '&');
        INLINE_URL_RE.lastIndex = 0;
        let m;
        let count = 0;
        while ((m = INLINE_URL_RE.exec(unescaped)) !== null && count < 20) {
          const url = toAbsUrl(m[0]);
          const cat = detectCategory(url);
          if (cat) {
            count++;
            pushItem({
              url: url,
              title: document.title || url.split('/').pop()?.split('?')[0] || cat,
              category: cat,
              contentType: '',
              sizeBytes: -1,
              resolution: '',
              durationSec: 0,
              thumbnailUrl: '',
              isDrm: false,
              language: '',
              label: ''
            });
          }
        }
      }
    } catch (_) {}

    sendItems(batch);
    scheduleInlineSync();
  }

  const videoPlaying = () => Array.from(document.querySelectorAll('video'))
    .some((video) => !video.paused && !video.ended);

  // A scan reads the whole page on the same thread that feeds the video.
  let queuedScan = null;
  function scanSoon() {
    if (queuedScan) return;
    queuedScan = setTimeout(() => {
      queuedScan = null;
      scan();
    }, videoPlaying() ? 10000 : 2000);
  }

  document.addEventListener('play', (ev) => {
    if (useAppVideoPlayer && !dismissedForPage && ev.target && ev.target.tagName === 'VIDEO') {
      scheduleInlineSync();
    }
    scanSoon();
  }, true);
  document.addEventListener('loadedmetadata', () => { scanSoon(); scheduleInlineSync(); }, true);
  document.addEventListener('canplay', () => { scanSoon(); scheduleInlineSync(); }, true);
  document.addEventListener('encrypted', () => scheduleInlineSync(), true);
  document.addEventListener('yt-navigate-finish', () => {
    seenUrls.clear();
    latestTabMedia = null;
    setTimeout(scan, 250);
    setTimeout(scan, 1200);
  }, true);
  document.addEventListener('yt-page-data-updated', () => setTimeout(scan, 200), true);
  window.addEventListener('popstate', handlePossibleSpaNavigation);
  window.addEventListener('scroll', scheduleInlineSync, { passive: true, capture: true });
  window.addEventListener('resize', scheduleInlineSync, { passive: true });
  window.addEventListener('pagehide', restoreSiteVideo);

  try {
    browser.runtime.onMessage.addListener((msg) => {
      if (!msg) return;
      if (msg.type === 'RESCAN') {
        seenUrls.clear();
        dismissedForPage = false;
        scan();
      } else if (msg.type === 'SET_APP_PLAYER') {
        useAppVideoPlayer = Boolean(msg.enabled);
        dismissedForPage = false;
        if (!useAppVideoPlayer) {
          restoreSiteVideo();
        } else {
          scheduleInlineSync();
        }
      } else if (msg.type === 'SKIP_AD') {
        skipSiteAd();
      } else if (msg.type === 'RESTORE_SITE_PLAYER') {
        dismissedForPage = true;
        restoreSiteVideo();
      } else if (msg.type === 'LATEST_TAB_MEDIA' && msg.item) {
        latestTabMedia = msg.item;
        if (useAppVideoPlayer && !dismissedForPage) scheduleInlineSync();
      }
    });
  } catch (_) {}

  try {
    browser.runtime.sendMessage({ type: 'GET_CONFIG' }).then((resp) => {
      if (resp) {
        useAppVideoPlayer = Boolean(resp.useAppVideoPlayer);
        if (resp.latestMedia) latestTabMedia = resp.latestMedia;
        if (useAppVideoPlayer) scheduleInlineSync();
      }
    }).catch(() => {});
  } catch (_) {}

  notifyReady();
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', () => {
      scan();
      scheduleBurstScans();
    }, { once: true });
  } else {
    scan();
    scheduleBurstScans();
  }
  setInterval(() => {
    if (document.hidden) return;
    scanSoon();
    if (useAppVideoPlayer && !dismissedForPage) scheduleInlineSync();
  }, 8000);
  try {
    // Busy pages, video players above all, change many times a second.
    const obs = new MutationObserver(scanSoon);
    obs.observe(document.documentElement, { childList: true, subtree: true });
  } catch (_) {}
})();
