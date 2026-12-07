package com.example.engine

import com.example.model.CodeMode
import com.example.model.CodeTemplate

object HtmlComposer {

    /**
     * Wraps user HTML/CSS/JS (or standalone code) into a full HTML5 document with a deterministic
     * virtual clock (`window.__stepToTime(ms)`) that controls both `requestAnimationFrame` /
     * `performance.now()` and CSS Web Animations (`document.getAnimations()`), while behaving
     * normally during live interactive preview.
     */
    fun buildDocument(
        html: String,
        css: String,
        js: String,
        singleFileCode: String,
        codeMode: CodeMode,
        width: Int,
        height: Int,
        virtualClockMode: Boolean
    ): String {
        val rawBodyHtml: String
        val rawCss: String
        val rawJs: String

        if (codeMode == CodeMode.SINGLE_FILE) {
            val trimmed = singleFileCode.trim()
            if (trimmed.contains("<html", ignoreCase = true) || trimmed.contains("<!doctype", ignoreCase = true)) {
                return injectClockHookIntoFullHtml(trimmed, virtualClockMode)
            }
            if (trimmed.contains("<") && trimmed.contains(">")) {
                rawBodyHtml = trimmed
                rawCss = ""
                rawJs = ""
            } else {
                // Treat pure JS or CSS snippet gracefully
                rawBodyHtml = "<canvas id=\"stage\"></canvas><div id=\"code-out\"></div>"
                rawCss = "body{background:#070713;color:#f4f6ff;font-family:monospace;}"
                rawJs = trimmed
            }
        } else {
            rawBodyHtml = html
            rawCss = css
            rawJs = js
        }

        val clockScript = buildVirtualClockScript(virtualClockMode)

        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
              <style>
                * { box-sizing: border-box; }
                html, body {
                  margin: 0;
                  padding: 0;
                  width: 100%;
                  height: 100%;
                  overflow: hidden;
                  background: #070713;
                }
                $rawCss
              </style>
              $clockScript
            </head>
            <body>
              $rawBodyHtml
              <script>
                try {
                  $rawJs
                } catch (e) {
                  var errEl = document.createElement('pre');
                  errEl.style.cssText = 'position:fixed;bottom:12px;left:12px;right:12px;padding:10px;background:rgba(251,113,133,0.18);border:1px solid #fb7185;color:#fecdd3;font-size:12px;border-radius:8px;white-space:pre-wrap;';
                  errEl.textContent = 'JS Error: ' + (e && e.message ? e.message : e);
                  document.body.appendChild(errEl);
                }
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    private fun injectClockHookIntoFullHtml(doc: String, virtualClockMode: Boolean): String {
        if (!virtualClockMode) return doc
        val hook = buildVirtualClockScript(true)
        val headCloseIdx = doc.indexOf("</head>", ignoreCase = true)
        return if (headCloseIdx >= 0) {
            doc.substring(0, headCloseIdx) + hook + doc.substring(headCloseIdx)
        } else {
            hook + doc
        }
    }

    private fun buildVirtualClockScript(virtualClockMode: Boolean): String {
        if (!virtualClockMode) {
            return "<script>window.__isVirtualClock = false;</script>"
        }
        return """
            <script>
              (function() {
                window.__isVirtualClock = true;
                var virtualNow = 0;
                var rafQueue = [];
                var baseDate = 1700000000000;
                if (window.performance) {
                  window.performance.now = function() { return virtualNow; };
                }
                Date.now = function() { return baseDate + virtualNow; };
                window.requestAnimationFrame = function(cb) {
                  rafQueue.push(cb);
                  return rafQueue.length;
                };
                window.cancelAnimationFrame = function() {};
                window.__stepToTime = function(targetMs) {
                  virtualNow = targetMs;
                  if (document.getAnimations) {
                    var anims = document.getAnimations();
                    for (var i = 0; i < anims.length; i++) {
                      try {
                        anims[i].pause();
                        anims[i].currentTime = targetMs;
                      } catch (_) {}
                    }
                  }
                  var batch = rafQueue.splice(0, rafQueue.length);
                  for (var j = 0; j < batch.length; j++) {
                    try { batch[j](virtualNow); } catch (err) { console.error(err); }
                  }
                };
              })();
            </script>
        """.trimIndent()
    }

    val defaultTemplates: List<CodeTemplate> = listOf(
        CodeTemplate(
            id = "neon_orbit",
            title = "Neon Orbit Studio",
            badge = "Canvas + CSS",
            html = """
                <div class="stage">
                  <canvas id="fx"></canvas>
                  <div class="card">
                    <span class="pill">CODE2VIDEO STUDIO</span>
                    <h1>Render Kode<br/>Jadi Video MP4</h1>
                    <p>HTML • CSS • JavaScript Engine</p>
                  </div>
                </div>
            """.trimIndent(),
            css = """
                .stage {
                  position: relative;
                  width: 100%;
                  height: 100%;
                  display: grid;
                  place-items: center;
                  background: radial-gradient(circle at 30% 20%, #26145c 0%, #070713 70%);
                  font-family: system-ui, -apple-system, sans-serif;
                }
                #fx {
                  position: absolute;
                  inset: 0;
                  width: 100%;
                  height: 100%;
                }
                .card {
                  position: relative;
                  z-index: 2;
                  text-align: center;
                  padding: 28px 32px;
                  border-radius: 24px;
                  background: rgba(15, 16, 33, 0.72);
                  border: 1.5px solid rgba(139, 92, 246, 0.5);
                  box-shadow: 0 20px 60px rgba(34, 211, 238, 0.18);
                  animation: floatCard 3s ease-in-out infinite alternate;
                }
                .pill {
                  display: inline-block;
                  padding: 6px 14px;
                  border-radius: 999px;
                  background: linear-gradient(90deg, #8b5cf6, #22d3ee);
                  color: #070713;
                  font-weight: 800;
                  font-size: 12px;
                  letter-spacing: 1.5px;
                }
                h1 {
                  margin: 16px 0 8px;
                  color: #f4f6ff;
                  font-size: clamp(24px, 5vw, 44px);
                  line-height: 1.15;
                }
                p {
                  margin: 0;
                  color: #22d3ee;
                  font-size: clamp(13px, 2.2vw, 18px);
                  letter-spacing: 0.8px;
                }
                @keyframes floatCard {
                  0% { transform: translateY(8px) scale(0.98); }
                  100% { transform: translateY(-8px) scale(1.02); }
                }
            """.trimIndent(),
            js = """
                const canvas = document.getElementById('fx');
                const ctx = canvas.getContext('2d');
                function resize() {
                  canvas.width = window.innerWidth || 720;
                  canvas.height = window.innerHeight || 720;
                }
                resize();
                const dots = Array.from({ length: 28 }, (_, i) => ({
                  angle: (i / 28) * Math.PI * 2,
                  radius: 90 + (i % 4) * 48,
                  speed: 0.0014 + (i % 3) * 0.0007,
                  size: 3 + (i % 4) * 1.5,
                  color: i % 2 === 0 ? '#22d3ee' : '#a78bfa'
                }));
                function draw(now) {
                  const w = canvas.width, h = canvas.height;
                  ctx.clearRect(0, 0, w, h);
                  const cx = w / 2, cy = h / 2;
                  const scale = Math.min(w, h) / 500;
                  ctx.strokeStyle = 'rgba(167, 139, 250, 0.22)';
                  ctx.lineWidth = 2;
                  [110, 165, 220].forEach((r, idx) => {
                    ctx.beginPath();
                    ctx.arc(cx, cy, r * scale, 0, Math.PI * 2);
                    ctx.stroke();
                  });
                  dots.forEach(d => {
                    const a = d.angle + now * d.speed;
                    const x = cx + Math.cos(a) * d.radius * scale;
                    const y = cy + Math.sin(a) * d.radius * scale;
                    ctx.fillStyle = d.color;
                    ctx.beginPath();
                    ctx.arc(x, y, d.size * scale, 0, Math.PI * 2);
                    ctx.fill();
                  });
                  requestAnimationFrame(draw);
                }
                requestAnimationFrame(draw);
            """.trimIndent(),
            singleFileCode = """
                <!DOCTYPE html>
                <html>
                <head>
                  <style>
                    body { margin:0; height:100vh; display:grid; place-items:center; background:#070713; color:#f4f6ff; font-family:monospace; }
                    .box { padding:28px 36px; border:2px solid #22d3ee; border-radius:20px; background:#131526; text-align:center; animation:pulse 2s infinite alternate; }
                    @keyframes pulse { from { transform:scale(0.95); box-shadow:0 0 12px #8b5cf6; } to { transform:scale(1.05); box-shadow:0 0 36px #22d3ee; } }
                  </style>
                </head>
                <body>
                  <div class="box">
                    <h2>&lt;/&gt; Single-File Studio</h2>
                    <p id="timer">Frame time: 0.00s</p>
                  </div>
                  <script>
                    function tick(t){
                      document.getElementById('timer').textContent = 'Frame time: ' + (t/1000).toFixed(2) + 's';
                      requestAnimationFrame(tick);
                    }
                    requestAnimationFrame(tick);
                  </script>
                </body>
                </html>
            """.trimIndent()
        ),
        CodeTemplate(
            id = "typing_code",
            title = "Code Typing Motion",
            badge = "Typo + Glow",
            html = """
                <div class="wrap">
                  <div class="terminal">
                    <div class="bar">
                      <span class="dot r"></span>
                      <span class="dot y"></span>
                      <span class="dot g"></span>
                      <span class="name">studio.js</span>
                    </div>
                    <pre id="code"></pre>
                  </div>
                </div>
            """.trimIndent(),
            css = """
                .wrap {
                  width: 100%; height: 100%;
                  display: grid; place-items: center;
                  background: linear-gradient(135deg, #070713, #170e38);
                  padding: 24px;
                }
                .terminal {
                  width: 92%; max-width: 680px;
                  background: #0f1021;
                  border: 1.5px solid #3b3f73;
                  border-radius: 18px;
                  overflow: hidden;
                  box-shadow: 0 24px 64px rgba(0, 0, 0, 0.55);
                }
                .bar {
                  display: flex; align-items: center; gap: 8px;
                  padding: 12px 16px;
                  background: #1a1c36;
                  border-bottom: 1px solid #2c3158;
                }
                .dot { width: 11px; height: 11px; border-radius: 50%; display: inline-block; }
                .r { background: #fb7185; } .y { background: #fbbf24; } .g { background: #34d399; }
                .name { margin-left: 8px; color: #b4bcd9; font-family: monospace; font-size: 13px; }
                #code {
                  margin: 0; padding: 22px;
                  color: #22d3ee;
                  font-family: monospace;
                  font-size: clamp(13px, 2.3vw, 18px);
                  line-height: 1.6;
                  min-height: 200px;
                  white-space: pre-wrap;
                }
            """.trimIndent(),
            js = """
                const snippet = [
                  'const studio = new Code2Video({',
                  '  aspectRatio: "16:9",',
                  '  quality: "1080p",',
                  '  fps: 60',
                  '});',
                  '',
                  'await studio.renderMP4();',
                  '// Siap diekspor!'
                ].join('\n');
                const el = document.getElementById('code');
                function loop(t) {
                  const chars = Math.floor((t / 45) % (snippet.length + 12));
                  const cursor = Math.floor(t / 350) % 2 === 0 ? '▌' : ' ';
                  el.textContent = snippet.slice(0, Math.min(chars, snippet.length)) + cursor;
                  requestAnimationFrame(loop);
                }
                requestAnimationFrame(loop);
            """.trimIndent(),
            singleFileCode = ""
        ),
        CodeTemplate(
            id = "equalizer_wave",
            title = "Cyber Spectrum Wave",
            badge = "JS Canvas",
            html = """
                <div class="scene">
                  <canvas id="wave"></canvas>
                  <div class="hud">LIVE SPECTRUM</div>
                </div>
            """.trimIndent(),
            css = """
                .scene { position: relative; width: 100%; height: 100%; background: #060612; }
                #wave { width: 100%; height: 100%; display: block; }
                .hud {
                  position: absolute; top: 24px; left: 24px;
                  padding: 8px 14px; border-radius: 10px;
                  background: rgba(139, 92, 246, 0.25);
                  border: 1px solid #8b5cf6;
                  color: #f4f6ff; font-family: monospace; font-weight: 700; font-size: 13px;
                }
            """.trimIndent(),
            js = """
                const c = document.getElementById('wave');
                const ctx = c.getContext('2d');
                c.width = window.innerWidth || 720;
                c.height = window.innerHeight || 720;
                function render(t) {
                  const w = c.width, h = c.height;
                  ctx.fillStyle = '#060612';
                  ctx.fillRect(0, 0, w, h);
                  const bars = 28;
                  const gap = 8;
                  const barW = (w - 80 - (bars - 1) * gap) / bars;
                  for (let i = 0; i < bars; i++) {
                    const wave = Math.abs(Math.sin(t * 0.004 + i * 0.35)) * 0.65 + 0.15;
                    const barH = wave * (h * 0.65);
                    const x = 40 + i * (barW + gap);
                    const y = (h - barH) / 2;
                    const grad = ctx.createLinearGradient(0, y, 0, y + barH);
                    grad.addColorStop(0, '#22d3ee');
                    grad.addColorStop(1, '#8b5cf6');
                    ctx.fillStyle = grad;
                    ctx.fillRect(x, y, Math.max(4, barW), barH);
                  }
                  requestAnimationFrame(render);
                }
                requestAnimationFrame(render);
            """.trimIndent(),
            singleFileCode = ""
        ),
        CodeTemplate(
            id = "css_holo_card",
            title = "3D Holo Showcase",
            badge = "Pure CSS",
            html = """
                <div class="bg">
                  <div class="holo">
                    <div class="badge">CSS 3D</div>
                    <h2>Motion Card</h2>
                    <p>Animasi CSS murni tanpa library eksternal</p>
                  </div>
                </div>
            """.trimIndent(),
            css = """
                .bg {
                  width: 100%; height: 100%;
                  display: grid; place-items: center;
                  background: radial-gradient(circle at center, #1e1b4b, #050510);
                  perspective: 900px;
                  font-family: system-ui, sans-serif;
                }
                .holo {
                  width: 76%; max-width: 420px; padding: 32px;
                  border-radius: 24px;
                  background: linear-gradient(135deg, rgba(139,92,246,0.35), rgba(34,211,238,0.22));
                  border: 2px solid rgba(255,255,255,0.22);
                  color: #fff;
                  text-align: center;
                  animation: spin3d 4s ease-in-out infinite alternate;
                }
                .badge {
                  display: inline-block; padding: 4px 12px; border-radius: 8px;
                  background: #22d3ee; color: #050510; font-weight: 800; font-size: 12px;
                }
                h2 { margin: 14px 0 8px; font-size: 32px; }
                p { margin: 0; color: #cbd5e1; font-size: 15px; }
                @keyframes spin3d {
                  0% { transform: rotateY(-18deg) rotateX(8deg); }
                  100% { transform: rotateY(18deg) rotateX(-8deg); }
                }
            """.trimIndent(),
            js = "",
            singleFileCode = ""
        )
    )
}
