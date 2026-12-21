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

    private val ignoredSubstrings = listOf(
        ".ts?", ".m4s", ".cmfv", ".cmfa", "/favicon",
        ".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg", ".css", ".js",
        ".woff", ".woff2", ".ttf", ".json", ".xml"
    )

    // Common video ad networks, trackers, and pre-roll/mid-roll endpoints
    private val adUrlTokens = listOf(
        "doubleclick.", "googlesyndication.", "google-analytics.", "googletagmanager.",
        "exoclick", "trafficjunky", "juicyads", "popads", "popcash", "adsterra",
        "propellerads", "outbrain", "taboola", "adnxs", "criteo", "rubiconproject",
        "pubmatic", "moatads", "adsrvr", "adsystem", "adserver", "imasdk",
        "/ads/", "/ad/", "_ad_", "-ad-", "vast", "vmap", "preroll", "midroll",
        "postroll", "interstitial", "advert", "sponsor", "promo_", "/promo/",
        "banner", "livecam", "camgirl", "chaturbate", "stripchat", "bongacams",
        "clickadu", "tsyndicate", "magsrv", "realsrv", "a-ads", "hilltopads"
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
        if (adUrlTokens.any { lower.contains(it) }) return true
        val pathOnly = lower.substringBefore('?')
        if (previewUrlTokens.any { pathOnly.contains(it) }) return true
        // Skip tiny explicit duration query markers like &dur=5 or &length=20
        val durMatch = Regex("""[?&](?:dur|duration|len|length)=(\d+)""").find(lower)
        val durSec = durMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (durSec != null && durSec in 1..24) return true
        return false
    }

    fun isLikelyVideoUrl(url: String): Boolean {
        if (url.isBlank() || url.startsWith("blob:") || url.startsWith("data:")) return false
        val lower = url.lowercase(Locale.US)
        if (ignoredSubstrings.any { lower.contains(it) }) return false
        if (isAdOrPreviewUrl(lower)) return false
        val pathOnly = lower.substringBefore('?').substringBefore('#')
        if (hlsExtensions.any { pathOnly.endsWith(it) }) return true
        if (dashExtensions.any { pathOnly.endsWith(it) }) return true
        if (videoExtensions.any { pathOnly.endsWith(it) }) return true
        if (pathOnly.endsWith(".ts")) return false
        if (lower.contains("mime=video") || lower.contains("format=mp4") || lower.contains("type=m3u8")) {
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

            var adPattern = /(\bad\b|\bads\b|advert|banner|sponsor|promo|preroll|popup|popunder|livecam|widget|thumb-preview|video-preview|hover-preview)/i;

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

              // Strictly skip short clips / hover previews / ad bumpers (< 25s or muted looping)
              if (v.muted && v.loop && d > 0 && d < 45) continue;
              if (d > 0 && d < 25) continue;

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
              // Pick ONLY the single highest-scoring MAIN video player on the page!
              var best = scored[0];
              var mv = best.video;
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
            }

            // Also inspect inline <script> blocks for multi-quality JSON player configs
            // (e.g., mediaDefinitions, qualityItems, sources, formats, files)
            try {
              var scripts = document.querySelectorAll('script:not([src])');
              var maxScripts = Math.min(scripts.length, 40);
              var cfgRegex = /https?:\/\/[^"'\s<>\\]+?(?:\.m3u8|\.mp4|get_media[^"'\s<>\\]*|mediaDefinitions[^"'\s<>\\]*)(?:\?[^"'\s<>\\]*)?/gi;

              function pushQualityObj(obj) {
                if (!obj || typeof obj !== 'object') return;
                var u = obj.videoUrl || obj.url || obj.src || obj.file || '';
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

              var mainDur = (scored.length > 0 && scored[0].duration) ? scored[0].duration : 0;

              for (var sIdx = 0; sIdx < maxScripts; sIdx++) {
                var txt = scripts[sIdx].textContent || '';
                if (txt.length < 20 || txt.length > 450000) continue;
                if (!/(mediaDefinitions|qualityItems|"sources"|"videoUrl"|"contentUrl"|\.m3u8|\.mp4)/i.test(txt)) continue;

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
                  for (var ci = bStart; ci < Math.min(txt.length, bStart + 25000); ci++) {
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

                // Regex fallback for standalone absolute .m3u8 / .mp4 URLs inside player script
                if (results.length < 6) {
                  var m;
                  var cap = 0;
                  while ((m = cfgRegex.exec(txt)) !== null && cap < 12) {
                    cap++;
                    var cleanUrl = m[0].replace(/\\\//g, '/').replace(/&amp;/g, '&');
                    addItem(cleanUrl, defaultPoster, 0, 0, mainDur || 0, '', hasDrm, 1500);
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
}
