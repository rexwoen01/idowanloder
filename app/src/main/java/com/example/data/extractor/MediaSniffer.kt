package com.example.data.extractor

import java.util.Locale

/**
 * Classifies network URLs & MIME types intercepted by WebView, aggressively filters
 * out video advertisements / hover previews / thumbnails, and provides a scoring
 * DOM extractor that isolates the MAIN video playing on the page.
 */
object MediaSniffer {

    private val videoExtensions = listOf(
        ".mp4", ".m4v", ".webm", ".mkv", ".mov", ".flv", ".3gp", ".avi"
    )

    private val hlsExtensions = listOf(".m3u8")
    private val dashExtensions = listOf(".mpd")

    private val ignoredPathExtensions = listOf(
        ".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg", ".css", ".js",
        ".woff", ".woff2", ".ttf", ".json", ".xml", ".m4s", ".cmfv", ".cmfa"
    )

    private val ignoredSubstrings = listOf(
        ".ts?", "/favicon"
    )

    // Common video ad networks, trackers, and pre-roll/mid-roll endpoints
    private val adHostTokens = listOf(
        "doubleclick.", "googlesyndication.", "google-analytics.", "googletagmanager.",
        "exoclick", "trafficjunky", "juicyads", "popads", "popcash", "adsterra",
        "propellerads", "outbrain", "taboola", "adnxs", "criteo", "rubiconproject",
        "pubmatic", "moatads", "adsrvr", "adsystem", "adserver", "imasdk",
        "livecam", "camgirl", "chaturbate", "stripchat", "bongacams",
        "clickadu", "tsyndicate", "magsrv", "realsrv", "a-ads", "hilltopads"
    )

    private val adPathTokens = listOf(
        "/ads/", "/ad/", "vast", "vmap", "preroll", "midroll",
        "postroll", "interstitial", "advert", "/promo/", "banner"
    )

    // Common low-quality hover-preview / thumbnail / animated-loop clip patterns
    private val previewUrlTokens = listOf(
        "preview", "teaser", "thumb", "thumbnail", "sprite", "hover",
        "gif.mp4", "loop.mp4", "mini.mp4", "short.mp4", "sample.mp4",
        "_small.mp4", "-small.mp4", "_t.mp4", "_p.mp4", "_pv.", "vtt",
        "storyboard", "timeline", "mosaic", "intro_ad", "outro_ad",
        "144p_preview", "240p_preview", "360p_preview", "trailer_mini"
    )

    fun isAdOrPreviewUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        val host = runCatching {
            android.net.Uri.parse(lower).host.orEmpty()
        }.getOrDefault("")
        if (host.isNotBlank() && adHostTokens.any { host.contains(it) }) return true
        if (adPathTokens.any { pathOnly.contains(it) }) return true
        if (previewUrlTokens.any { pathOnly.contains(it) }) return true
        // Skip tiny explicit duration query markers like &dur=5 or &length=10
        val durMatch = Regex("""[?&](?:dur|duration|len|length)=(\d+)""").find(lower)
        val durSec = durMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (durSec != null && durSec in 1..9) return true
        return false
    }

    fun isLikelyVideoUrl(url: String): Boolean {
        if (url.isBlank() || url.startsWith("blob:") || url.startsWith("data:")) return false
        val lower = url.lowercase(Locale.US)
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        if (ignoredSubstrings.any { lower.contains(it) }) return false
        if (ignoredPathExtensions.any { pathOnly.endsWith(it) }) return false
        if (isAdOrPreviewUrl(lower)) return false
        if (hlsExtensions.any { pathOnly.endsWith(it) }) return true
        if (dashExtensions.any { pathOnly.endsWith(it) }) return true
        if (videoExtensions.any { pathOnly.endsWith(it) }) return true
        if (pathOnly.endsWith(".ts")) return false
        if (lower.contains("mime=video") ||
            lower.contains("format=mp4") ||
            lower.contains("format=m3u8") ||
            lower.contains("type=m3u8")
        ) {
            return true
        }
        return false
    }

    fun isHlsUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        val path = lower.substringBefore('?').substringBefore('#')
        return path.endsWith(".m3u8") || lower.contains("format=m3u8") || lower.contains("type=m3u8")
    }

    fun isDashUrl(url: String): Boolean {
        val path = url.lowercase(Locale.US).substringBefore('?').substringBefore('#')
        return path.endsWith(".mpd")
    }

    fun isLikelyVideoMime(mime: String?): Boolean {
        if (mime.isNullOrBlank()) return false
        val m = mime.lowercase(Locale.US)
        return m.startsWith("video/") ||
            m.contains("mpegurl") ||
            m.contains("dash+xml")
    }

    fun detectExtension(url: String): String {
        val path = url.lowercase(Locale.US).substringBefore('?').substringBefore('#')
        return when {
            path.endsWith(".m3u8") -> "m3u8"
            path.endsWith(".mpd") -> "mpd"
            path.endsWith(".webm") -> "webm"
            path.endsWith(".mkv") -> "mkv"
            path.endsWith(".mov") -> "mov"
            path.endsWith(".m4v") -> "m4v"
            path.endsWith(".flv") -> "flv"
            path.endsWith(".3gp") -> "3gp"
            else -> "mp4"
        }
    }

    /**
     * Scores every `<video>` element on the page and returns ONLY the MAIN playing/primary
     * video (plus its `<source>` quality variants), ignoring muted hover previews,
     * tiny thumbnails, and videos inside ad/banner containers.
     */
    val domExtractorScript: String = """
        (function() {
          try {
            var results = [];
            var seen = {};
            var pageTitle = document.title || '';
            var ogImageMeta = document.querySelector('meta[property="og:image"], meta[name="twitter:image"]');
            var defaultPoster = ogImageMeta ? ogImageMeta.getAttribute('content') : '';

            var adPattern = /(?:^|[\s_-])(ad[-_]container|ad[-_]wrapper|ad[-_]banner|ad[-_]box|ad[-_]slot|ima[-_]ad|vast[-_]ad|preroll|midroll|popunder|livecam|thumb[-_]preview|video[-_]preview|hover[-_]preview|sponsored[-_]content|advertising)(?:$|[\s_-])/i;

            function isInsideAdContainer(el) {
              var cur = el;
              var depth = 0;
              while (cur && depth < 6) {
                var id = (cur.id || '') + ' ' + (typeof cur.className === 'string' ? cur.className : '');
                if (adPattern.test(id)) return true;
                cur = cur.parentElement;
                depth++;
              }
              return false;
            }

            function looksLikePreviewUrl(u) {
              if (!u) return true;
              var l = u.toLowerCase();
              return /(preview|teaser|thumb|sprite|hover|gif\.mp4|loop\.mp4|mini\.mp4|vast|vmap|preroll|adserver|exoclick|trafficjunky|juicyads|doubleclick|livecam)/i.test(l);
            }

            function addItem(url, poster, width, height, duration, label, isDrm, score) {
              if (!url || typeof url !== 'string') return;
              if (url.indexOf('blob:') === 0 || url.indexOf('data:') === 0) return;
              if (looksLikePreviewUrl(url)) return;
              var absUrl = url;
              try { absUrl = new URL(url, window.location.href).href; } catch(e) {}
              if (seen[absUrl]) return;
              seen[absUrl] = true;
              results.push({
                url: absUrl,
                poster: poster || defaultPoster || '',
                width: width || 0,
                height: height || 0,
                duration: (duration && isFinite(duration) && duration > 0) ? Math.round(duration) : 0,
                label: label || '',
                drm: !!isDrm,
                score: score || 0
              });
            }

            var hasDrm = false;
            var videos = document.querySelectorAll('video');
            var scored = [];

            for (var i = 0; i < videos.length; i++) {
              var v = videos[i];
              if (v.mediaKeys) hasDrm = true;
              if (isInsideAdContainer(v)) continue;

              var rect = v.getBoundingClientRect();
              var area = Math.max(0, rect.width) * Math.max(0, rect.height);
              var d = (v.duration && isFinite(v.duration)) ? v.duration : 0;
              var w = v.videoWidth || 0;
              var h = v.videoHeight || 0;

              // Strictly skip tiny short clips / hover previews / muted looping ad bumpers
              if (v.muted && v.loop && d > 0 && d < 35) continue;
              if (d > 0 && d < 10) continue;

              var score = 0;
              if (!v.paused && !v.ended) score += 10000;   // Currently playing!
              if (!v.muted) score += 3000;                // Has real audio!
              if (!v.loop) score += 1500;
              if (v.controls) score += 2000;              // Main player has controls
              if (d >= 60) score += 5000;
              else if (d >= 20) score += 2000;
              score += Math.min(8000, area / 40);
              score += Math.min(6000, (w * h) / 400);

              var sources = v.querySelectorAll('source');
              if (sources.length >= 2) score += 3500;     // Multi-quality main player!

              var hasAnyUrl = !!(v.currentSrc || v.src || sources.length > 0);
              if (hasAnyUrl) {
                scored.push({ video: v, score: score, duration: d, width: w, height: h });
              }
            }

            scored.sort(function(a, b) { return b.score - a.score; });

            if (scored.length > 0) {
              // Pick the highest-scoring MAIN video that yields at least one non-blob URL
              for (var bi = 0; bi < scored.length; bi++) {
                var best = scored[bi];
                var mv = best.video;
                var beforeCount = results.length;
                var p = mv.getAttribute('poster') || defaultPoster || '';
                if (p) { try { p = new URL(p, window.location.href).href; } catch(e) {} }
                if (mv.currentSrc) addItem(mv.currentSrc, p, best.width, best.height, best.duration, '', hasDrm, best.score);
                if (mv.src) addItem(mv.src, p, best.width, best.height, best.duration, '', hasDrm, best.score);
                var srcs = mv.querySelectorAll('source');
                for (var j = 0; j < srcs.length; j++) {
                  var s = srcs[j];
                  var lbl = s.getAttribute('label') || s.getAttribute('size') || s.getAttribute('res') || '';
                  addItem(s.getAttribute('src'), p, best.width, best.height, best.duration, lbl, hasDrm, best.score);
                }
                if (results.length > beforeCount) break;
              }
            }

            // Also inspect inline <script> blocks for multi-quality JSON player configs
            // (e.g., mediaDefinitions, qualityItems, sources, formats, files)
            try {
              var scripts = document.querySelectorAll('script:not([src])');
              var maxScripts = Math.min(scripts.length, 60);
              var mainDur = (scored.length > 0 && scored[0].duration) ? scored[0].duration : 0;

              function pushQualityObj(obj) {
                if (!obj || typeof obj !== 'object') return;
                var u = obj.videoUrl || obj.video_url || obj.hlsUrl || obj.hls_url || obj.mp4Url || obj.url || obj.src || obj.file || '';
                if (typeof u !== 'string' || !u) return;
                u = u.replace(/\\\//g, '/').replace(/&amp;/g, '&');
                if (u.indexOf('//') === 0) u = window.location.protocol + u;
                if (u.indexOf('http') !== 0) return;
                if (looksLikePreviewUrl(u)) return;
                var qRaw = obj.quality || obj.label || obj.res || obj.height || '';
                if (Array.isArray(qRaw)) qRaw = qRaw[0] || '';
                var qStr = String(qRaw);
                var h = 0;
                var hm = qStr.match(/(2160|1440|1080|720|480|360|240)/);
                if (hm) h = parseInt(hm[1], 10);
                var fmt = String(obj.format || '').toLowerCase();
                if (fmt === 'hls' || u.indexOf('.m3u8') !== -1 || u.indexOf('.mp4') !== -1 || u.indexOf('get_media') !== -1) {
                  addItem(u, defaultPoster, 0, h, mainDur || 0, h > 0 ? (h + 'p') : qStr, hasDrm, 6000 + h);
                }
              }

              for (var sIdx = 0; sIdx < maxScripts; sIdx++) {
                var txt = scripts[sIdx].textContent || '';
                if (txt.length < 20 || txt.length > 600000) continue;
                if (!/(mediaDefinitions|qualityItems|"sources"|"videoUrl"|video_url|hlsUrl|hls_url|"contentUrl"|\.m3u8|\.mp4)/i.test(txt)) continue;

                // Try extracting balanced mediaDefinitions:[...] or qualityItems:[...] arrays
                var arrKeys = ['mediaDefinitions', 'qualityItems', 'sources', 'qualities'];
                for (var ak = 0; ak < arrKeys.length; ak++) {
                  var key = arrKeys[ak];
                  var kPos = txt.indexOf('"' + key + '"');
                  if (kPos === -1) kPos = txt.indexOf(key + ':');
                  if (kPos === -1) continue;
                  var bStart = txt.indexOf('[', kPos);
                  if (bStart === -1 || bStart - kPos > 24) continue;
                  var depth = 0;
                  var bEnd = -1;
                  for (var ci = bStart; ci < Math.min(txt.length, bStart + 35000); ci++) {
                    var ch = txt.charAt(ci);
                    if (ch === '[') depth++;
                    else if (ch === ']') {
                      depth--;
                      if (depth === 0) { bEnd = ci + 1; break; }
                    }
                  }
                  if (bEnd > bStart) {
                    try {
                      var parsedArr = JSON.parse(txt.slice(bStart, bEnd));
                      if (Array.isArray(parsedArr)) {
                        for (var pi = 0; pi < parsedArr.length; pi++) {
                          pushQualityObj(parsedArr[pi]);
                        }
                      }
                    } catch(e) {}
                  }
                }

                // Regex fallback after unescaping JSON-escaped slashes (https:\/\/...)
                if (results.length < 8) {
                  var unescapedTxt = txt.replace(/\\\//g, '/').replace(/&amp;/g, '&');
                  var cfgRegex = /https?:\/\/[^"'\s<>\\]+?(?:\.m3u8|\.mp4|get_media[^"'\s<>\\]*|mediaDefinitions[^"'\s<>\\]*)(?:\?[^"'\s<>\\]*)?/gi;
                  var m;
                  var cap = 0;
                  while ((m = cfgRegex.exec(unescapedTxt)) !== null && cap < 14) {
                    cap++;
                    addItem(m[0], defaultPoster, 0, 0, mainDur || 0, '', hasDrm, 1500);
                  }
                }
              }
            } catch(e) {}

            // Fallback to OpenGraph / JSON-LD only if nothing else produced URLs
            if (results.length === 0) {
              var metas = document.querySelectorAll(
                'meta[property="og:video"], meta[property="og:video:url"], meta[property="og:video:secure_url"], meta[name="twitter:player:stream"]'
              );
              for (var m = 0; m < metas.length; m++) {
                addItem(metas[m].getAttribute('content'), defaultPoster, 0, 0, 0, 'OG', hasDrm, 100);
              }

              var ldScripts = document.querySelectorAll('script[type="application/ld+json"]');
              for (var k = 0; k < ldScripts.length; k++) {
                try {
                  var data = JSON.parse(ldScripts[k].textContent || '{}');
                  var arr = Array.isArray(data) ? data : [data];
                  for (var n = 0; n < arr.length; n++) {
                    var obj = arr[n];
                    if (obj && (obj['@type'] === 'VideoObject' || obj.contentUrl) && obj.contentUrl) {
                      addItem(obj.contentUrl, obj.thumbnailUrl || defaultPoster, 0, 0, 0, 'LD', hasDrm, 120);
                    }
                  }
                } catch(e) {}
              }
            }

            return JSON.stringify({
              title: pageTitle,
              poster: defaultPoster,
              hasDrm: hasDrm,
              items: results
            });
          } catch(err) {
            return JSON.stringify({ title: '', poster: '', hasDrm: false, items: [] });
          }
        })();
    """.trimIndent()

    fun isLikelyMediaConfigUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        if (isAdOrPreviewUrl(lower)) return false
        return lower.contains("/media/mp4") ||
            lower.contains("get_media") ||
            lower.contains("mediadefinitions") ||
            (lower.contains("playlist") && lower.contains("json"))
    }

    /**
     * Lightweight idempotent tracker for in-app Video Assistant inside WebView.
     * Detects actively playing or ready <video> elements (including live streams
     * and blob/MSE HLS players) and reports position/size to window.VideoAssistantBridge.
     */
    val videoAssistantTrackerScript: String = """
        (function() {
          if (window.__vaTrackerInstalled) {
            if (typeof window.__vaReport === 'function') window.__vaReport();
            return 'already';
          }
          window.__vaTrackerInstalled = true;
          window.__vaActiveVideo = null;
          window.__vaLastPlayTs = 0;
          window.__vaBoundDocs = [];

          var adPattern = /(?:^|[\s_-])(ad[-_]container|ad[-_]wrapper|ad[-_]banner|ad[-_]box|ad[-_]slot|ima[-_]ad|vast[-_]ad|preroll|midroll|popunder|livecam|thumb[-_]preview|video[-_]preview|hover[-_]preview|sponsored[-_]content|advertising)(?:$|[\s_-])/i;

          function isAdEl(el) {
            var cur = el;
            var depth = 0;
            while (cur && depth < 7) {
              var id = (cur.id || '') + ' ' + (typeof cur.className === 'string' ? cur.className : '');
              if (adPattern.test(id)) return true;
              if (cur.parentElement) {
                cur = cur.parentElement;
              } else if (cur.getRootNode && cur.getRootNode().host) {
                cur = cur.getRootNode().host;
              } else {
                break;
              }
              depth++;
            }
            return false;
          }

          function isRendered(el) {
            try {
              var cs = window.getComputedStyle(el);
              if (cs && (cs.display === 'none' || cs.visibility === 'hidden')) return false;
            } catch(e) {}
            return true;
          }

          function collectDocsAndVideos(root, docOut, vidOut, iframeOut, depth) {
            if (!root || depth > 5) return;
            try {
              if (root.nodeType === 9 && docOut.indexOf(root) === -1) docOut.push(root);
              var vids = root.querySelectorAll ? root.querySelectorAll('video') : [];
              for (var i = 0; i < vids.length; i++) vidOut.push(vids[i]);
              var all = root.querySelectorAll ? root.querySelectorAll('*') : [];
              var maxScan = Math.min(all.length, 400);
              for (var j = 0; j < maxScan; j++) {
                var el = all[j];
                if (el.shadowRoot) {
                  collectDocsAndVideos(el.shadowRoot, docOut, vidOut, iframeOut, depth + 1);
                }
              }
              var iframes = root.querySelectorAll ? root.querySelectorAll('iframe') : [];
              for (var k = 0; k < iframes.length; k++) {
                var fr = iframes[k];
                iframeOut.push(fr);
                try {
                  var fDoc = fr.contentDocument || (fr.contentWindow && fr.contentWindow.document);
                  if (fDoc) collectDocsAndVideos(fDoc, docOut, vidOut, iframeOut, depth + 1);
                } catch(e) {}
              }
            } catch(e) {}
          }

          function getEffectiveRect(el) {
            var r = el.getBoundingClientRect();
            try {
              var ownerWin = el.ownerDocument && el.ownerDocument.defaultView;
              if (ownerWin && ownerWin !== window && ownerWin.frameElement) {
                var fr = ownerWin.frameElement.getBoundingClientRect();
                return {
                  left: fr.left + r.left,
                  top: fr.top + r.top,
                  right: fr.left + r.right,
                  bottom: fr.top + r.bottom,
                  width: r.width,
                  height: r.height
                };
              }
            } catch(e) {}
            return r;
          }

          function getVideoSrc(v) {
            var src = v.currentSrc || v.src || '';
            if (!src) {
              var sEl = v.querySelector('source');
              if (sEl && sEl.getAttribute('src')) src = sEl.getAttribute('src');
            }
            if (src && src.indexOf('blob:') !== 0 && src.indexOf('data:') !== 0) {
              try {
                var base = (v.ownerDocument && v.ownerDocument.location && v.ownerDocument.location.href) || window.location.href;
                src = new URL(src, base).href;
              } catch(e) {}
            }
            return src || '';
          }

          function pickMainVideo(vids) {
            var best = null;
            var bestScore = -1;
            var vh = Math.max(1, window.innerHeight || 1);
            var vw = Math.max(1, window.innerWidth || 1);
            for (var i = 0; i < vids.length; i++) {
              var v = vids[i];
              if (isAdEl(v)) continue;
              if (!isRendered(v)) continue;
              var r = getEffectiveRect(v);
              if (r.width < 110 || r.height < 64) continue;
              if (r.bottom < 10 || r.top > vh - 10 || r.right < 10 || r.left > vw - 10) continue;
              var d = v.duration;
              var hasKnownDuration = (typeof d === 'number' && !isNaN(d) && isFinite(d) && d > 0);
              var isLive = (d === Infinity);
              // Skip tiny muted looping hover previews
              if (hasKnownDuration && v.muted && v.loop && d < 18) continue;
              if (v.autoplay && v.muted && v.loop && !v.controls && r.width < 220) continue;

              var isPlaying = !v.paused && !v.ended;
              var hasProgress = v.currentTime > 0 && v.readyState >= 1;
              var isReady = v.readyState >= 1;
              var hasSrc = !!getVideoSrc(v);
              var looksLikePlayer = v.controls || (r.width >= 200 && r.height >= 110);
              if (!isPlaying && !hasProgress && !isReady && !(hasSrc && looksLikePlayer) && !(v === window.__vaActiveVideo)) continue;

              var score = (r.width * r.height) / 100;
              if (isPlaying) score += 100000;
              if (hasProgress) score += 20000;
              if (hasSrc) score += 8000;
              if (!v.muted) score += 5000;
              if (isLive) score += 4000;
              if (v.controls) score += 3000;
              if (isReady) score += 2500;
              if (score > bestScore) {
                bestScore = score;
                best = { video: v, rect: r };
              }
            }
            return best;
          }

          function pickMainIframe(iframes) {
            var best = null;
            var bestArea = 0;
            var vh = Math.max(1, window.innerHeight || 1);
            var vw = Math.max(1, window.innerWidth || 1);
            for (var i = 0; i < iframes.length; i++) {
              var fr = iframes[i];
              if (isAdEl(fr)) continue;
              if (!isRendered(fr)) continue;
              var r = fr.getBoundingClientRect();
              if (r.width < 200 || r.height < 120) continue;
              if (r.bottom < 20 || r.top > vh - 20 || r.right < 20 || r.left > vw - 20) continue;
              var area = r.width * r.height;
              if (area > bestArea) {
                bestArea = area;
                best = r;
              }
            }
            return best;
          }

          var vaEvents = ['play', 'playing', 'pause', 'ended', 'loadedmetadata', 'loadeddata', 'canplay', 'canplaythrough', 'waiting', 'loadstart', 'seeked', 'volumechange'];
          function bindDocListeners(doc) {
            if (!doc || window.__vaBoundDocs.indexOf(doc) !== -1) return;
            window.__vaBoundDocs.push(doc);
            for (var i = 0; i < vaEvents.length; i++) {
              doc.addEventListener(vaEvents[i], function(ev) {
                if (ev.target && ev.target.tagName === 'VIDEO') {
                  window.__vaActiveVideo = ev.target;
                  if (ev.type === 'play' || ev.type === 'playing') {
                    window.__vaLastPlayTs = Date.now();
                  }
                  setTimeout(window.__vaReport, 100);
                }
              }, true);
            }
          }

          window.__vaReport = function() {
            try {
              var bridge = window.VideoAssistantBridge;
              if (!bridge || typeof bridge.onState !== 'function') return;
              var docs = [];
              var vids = [];
              var iframes = [];
              collectDocsAndVideos(document, docs, vids, iframes, 0);
              for (var di = 0; di < docs.length; di++) bindDocListeners(docs[di]);

              var vh = Math.max(1, window.innerHeight || 1);
              var vw = Math.max(1, window.innerWidth || 1);
              var picked = pickMainVideo(vids);
              var now = Date.now();
              if (!picked) {
                if (now - window.__vaLastPlayTs > 1500) {
                  var ir = pickMainIframe(iframes);
                  bridge.onState(JSON.stringify({
                    visible: false,
                    hasLargeIframe: !!ir,
                    iframeBottomRatio: ir ? Math.max(0, Math.min(1, ir.bottom / vh)) : 0.42
                  }));
                }
                return;
              }
              var v = picked.video;
              var r = picked.rect;
              window.__vaActiveVideo = v;
              var isPlaying = !v.paused && !v.ended;
              if (isPlaying) window.__vaLastPlayTs = now;
              var d = v.duration;
              var hasKnownDuration = (typeof d === 'number' && !isNaN(d) && isFinite(d) && d > 0);
              var isLive = (d === Infinity);
              var src = getVideoSrc(v);
              bridge.onState(JSON.stringify({
                visible: true,
                src: src,
                title: document.title || '',
                isLive: !!isLive,
                isPlaying: !!isPlaying,
                currentTimeSec: Math.max(0, Math.floor(v.currentTime || 0)),
                durationSec: hasKnownDuration ? Math.floor(d) : 0,
                rectTopRatio: Math.max(0, Math.min(1, r.top / vh)),
                rectBottomRatio: Math.max(0, Math.min(1, r.bottom / vh)),
                rectRightRatio: Math.max(0, Math.min(1, r.right / vw)),
                hasLargeIframe: false,
                iframeBottomRatio: 0.42
              }));
            } catch(err) {}
          };

          window.__vaPauseActiveVideo = function() {
            try {
              var v = window.__vaActiveVideo;
              if (!v) {
                var docs = [], vids = [], iframes = [];
                collectDocsAndVideos(document, docs, vids, iframes, 0);
                var p = pickMainVideo(vids);
                v = p ? p.video : null;
              }
              if (v && typeof v.pause === 'function') v.pause();
            } catch(e) {}
          };

          window.__vaFullscreenActiveVideo = function() {
            try {
              var v = window.__vaActiveVideo;
              if (!v) {
                var docs = [], vids = [], iframes = [];
                collectDocsAndVideos(document, docs, vids, iframes, 0);
                var p = pickMainVideo(vids);
                v = p ? p.video : null;
              }
              if (!v) return false;
              if (typeof v.requestFullscreen === 'function') {
                v.requestFullscreen();
                return true;
              } else if (typeof v.webkitRequestFullscreen === 'function') {
                v.webkitRequestFullscreen();
                return true;
              } else if (typeof v.webkitEnterFullscreen === 'function') {
                v.webkitEnterFullscreen();
                return true;
              }
            } catch(e) {}
            return false;
          };

          bindDocListeners(document);
          window.addEventListener('scroll', function() { window.__vaReport(); }, { passive: true });
          window.addEventListener('resize', function() { window.__vaReport(); }, { passive: true });
          setInterval(window.__vaReport, 600);
          setTimeout(window.__vaReport, 200);
          return 'installed';
        })();
    """.trimIndent()
}

