const fs = require('fs');
const path = require('path');
const { spawn, execFileSync } = require('child_process');
const crypto = require('crypto');

const OUTPUT_DIR = path.join(__dirname, 'output');
if (!fs.existsSync(OUTPUT_DIR)) {
  fs.mkdirSync(OUTPUT_DIR, { recursive: true });
}

function hasBinary(cmd) {
  try {
    execFileSync('which', [cmd], { stdio: 'ignore' });
    return true;
  } catch {
    return false;
  }
}

function getOptionalPuppeteer() {
  try {
    return require('puppeteer');
  } catch {
    return null;
  }
}

function makeEven(n) {
  const rounded = Math.round(n);
  return rounded % 2 === 0 ? rounded : rounded + 1;
}

function resolveDimensions(aspectRatio, quality) {
  const baseShortSide = {
    '480p': 480,
    '720p': 720,
    '1080p': 1080,
    '4k': 2160,
  }[String(quality || '720p').toLowerCase()] || 720;

  switch (aspectRatio) {
    case '9:16':
      return {
        width: makeEven(baseShortSide),
        height: makeEven((baseShortSide * 16) / 9),
      };
    case '1:1':
      return {
        width: makeEven(baseShortSide),
        height: makeEven(baseShortSide),
      };
    case '4:5':
      return {
        width: makeEven(baseShortSide),
        height: makeEven((baseShortSide * 5) / 4),
      };
    case '16:9':
    default:
      return {
        width: makeEven((baseShortSide * 16) / 9),
        height: makeEven(baseShortSide),
      };
  }
}

function buildCombinedHtml({ html, css, js, codeMode, rawCode, width, height }) {
  if (codeMode === 'single' && rawCode && rawCode.trim().length > 0) {
    const trimmed = rawCode.trim();
    if (trimmed.toLowerCase().includes('<html') || trimmed.toLowerCase().includes('<!doctype')) {
      return trimmed;
    }
    return `<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=${width}, initial-scale=1.0"/>
<style>
  html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #070713; }
</style>
</head>
<body>
${trimmed}
</body>
</html>`;
  }

  return `<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=${width}, initial-scale=1.0"/>
<style>
  * { box-sizing: border-box; }
  html, body {
    margin: 0;
    padding: 0;
    width: ${width}px;
    height: ${height}px;
    overflow: hidden;
    background: #070713;
  }
  ${css || ''}
</style>
</head>
<body>
  ${html || ''}
  <script>
    (function(){
      let virtualNow = 0;
      const rafQueue = [];
      window.__c2vVirtualClock = true;
      window.performance = window.performance || {};
      window.performance.now = () => virtualNow;
      Date.now = () => 1700000000000 + virtualNow;
      const origRaf = window.requestAnimationFrame;
      window.requestAnimationFrame = (cb) => {
        rafQueue.push(cb);
        return rafQueue.length;
      };
      window.__advanceFrame = (dtMs) => {
        virtualNow += dtMs;
        const batch = rafQueue.splice(0, rafQueue.length);
        for (const cb of batch) {
          try { cb(virtualNow); } catch (e) { console.error(e); }
        }
      };
      window.__resetVirtualClock = () => { virtualNow = 0; };
      if (!origRaf) window.requestAnimationFrame = (cb) => { rafQueue.push(cb); return rafQueue.length; };
    })();
  </script>
  <script>
    try {
      ${js || ''}
    } catch (err) {
      console.error('Code2Video JS error:', err);
    }
  </script>
</body>
</html>`;
}

function getCrfForQuality(quality) {
  switch (String(quality || '720p').toLowerCase()) {
    case '4k':
      return '16';
    case '1080p':
      return '18';
    case '720p':
      return '21';
    case '480p':
    default:
      return '24';
  }
}

async function renderWithPuppeteer(job, combinedHtml, options) {
  const puppeteer = getOptionalPuppeteer();
  if (!puppeteer) return false;

  const { width, height, fps, durationSec, quality } = options;
  const totalFrames = Math.max(1, Math.round(fps * durationSec));
  const outPath = job.outputPath;

  let browser;
  try {
    browser = await puppeteer.launch({
      headless: 'new',
      args: [
        '--no-sandbox',
        '--disable-setuid-sandbox',
        '--disable-dev-shm-usage',
        `--window-size=${width},${height}`,
      ],
    });

    const page = await browser.newPage();
    await page.setViewport({ width, height, deviceScaleFactor: 1 });
    await page.setContent(combinedHtml, { waitUntil: 'load' });

    const ffmpegArgs = [
      '-y',
      '-f', 'image2pipe',
      '-vcodec', 'png',
      '-framerate', String(fps),
      '-i', 'pipe:0',
      '-c:v', 'libx264',
      '-pix_fmt', 'yuv420p',
      '-preset', 'fast',
      '-crf', getCrfForQuality(quality),
      '-movflags', '+faststart',
      outPath,
    ];

    const ffmpeg = spawn('ffmpeg', ffmpegArgs, { stdio: ['pipe', 'ignore', 'pipe'] });
    let ffmpegStderr = '';
    ffmpeg.stderr.on('data', (d) => {
      ffmpegStderr += d.toString();
    });

    const ffmpegDone = new Promise((resolve, reject) => {
      ffmpeg.on('close', (code) => {
        if (code === 0) resolve();
        else reject(new Error(`FFmpeg exited with code ${code}: ${ffmpegStderr.slice(-400)}`));
      });
      ffmpeg.on('error', reject);
    });

    const dtMs = 1000 / fps;
    for (let i = 0; i < totalFrames; i++) {
      await page.evaluate((dt) => {
        if (typeof window.__advanceFrame === 'function') {
          window.__advanceFrame(dt);
        }
      }, dtMs);
      const pngBuffer = await page.screenshot({ type: 'png' });
      const canWrite = ffmpeg.stdin.write(pngBuffer);
      if (!canWrite) {
        await new Promise((r) => ffmpeg.stdin.once('drain', r));
      }
      job.currentFrame = i + 1;
      job.progress = Math.min(98, Math.round(((i + 1) / totalFrames) * 95));
      job.message = `Chromium frame ${i + 1}/${totalFrames}`;
    }

    ffmpeg.stdin.end();
    await ffmpegDone;
    return true;
  } finally {
    if (browser) {
      await browser.close().catch(() => {});
    }
  }
}

function escapeDrawtext(text) {
  return String(text || '')
    .replace(/\\/g, '\\\\')
    .replace(/:/g, '\\:')
    .replace(/'/g, "\\'")
    .replace(/%/g, '\\%');
}

async function renderWithFfmpegCodeStudio(job, payload, options) {
  const { width, height, fps, durationSec, quality } = options;
  const totalFrames = Math.max(1, Math.round(fps * durationSec));
  const outPath = job.outputPath;

  const snippetSource =
    payload.codeMode === 'single' && payload.rawCode
      ? payload.rawCode
      : [
          payload.html ? `<!-- HTML -->\n${payload.html}` : '',
          payload.css ? `/* CSS */\n${payload.css}` : '',
          payload.js ? `// JS\n${payload.js}` : '',
        ]
          .filter(Boolean)
          .join('\n\n');

  const lines = snippetSource
    .split(/\r?\n/)
    .slice(0, 14)
    .map((l) => l.slice(0, 56))
    .join('\n');

  const tempTextFile = path.join(OUTPUT_DIR, `${job.jobId}_code.txt`);
  fs.writeFileSync(tempTextFile, lines || '// Code2Video Studio', 'utf8');

  const title = escapeDrawtext(payload.title || 'Code2Video Studio Render');
  const badge = escapeDrawtext(`${width}x${height} | ${fps} FPS | ${quality.toUpperCase()}`);
  const fontSize = Math.max(14, Math.round(width / 46));
  const titleSize = Math.max(20, Math.round(width / 28));

  const filterComplex = [
    `color=c=#070713:s=${width}x${height}:r=${fps}:d=${durationSec}[bg]`,
    `[bg]drawbox=x=40:y=40:w=${width - 80}:h=${height - 80}:color=#131526@0.92:t=fill,` +
      `drawbox=x=40:y=40:w=${width - 80}:h=${height - 80}:color=#8B5CF6@0.75:t=3,` +
      `drawbox=x=40:y=40:w=${width - 80}:h=56:color=#1B1E38@1.0:t=fill,` +
      `drawtext=text='${title}':fontcolor=#F4F6FF:fontsize=${titleSize}:x=64:y=56,` +
      `drawtext=text='${badge}':fontcolor=#22D3EE:fontsize=${Math.max(12, Math.round(fontSize * 0.85))}:x=${width - 64}-tw:y=58,` +
      `drawtext=textfile='${tempTextFile.replace(/\\/g, '/').replace(/:/g, '\\:')}':fontcolor=#E2E8F0:fontsize=${fontSize}:line_spacing=8:x=64:y=124,` +
      `drawbox=x=64:y=${height - 64}:w='max(12,(${width - 128})*(t/${durationSec}))':h=8:color=#22D3EE:t=fill[v]`,
  ].join(';');

  const ffmpegArgs = [
    '-y',
    '-filter_complex', filterComplex,
    '-map', '[v]',
    '-c:v', 'libx264',
    '-pix_fmt', 'yuv420p',
    '-preset', 'fast',
    '-crf', getCrfForQuality(quality),
    '-t', String(durationSec),
    '-movflags', '+faststart',
    outPath,
  ];

  await new Promise((resolve, reject) => {
    const proc = spawn('ffmpeg', ffmpegArgs, { stdio: ['ignore', 'ignore', 'pipe'] });
    let stderr = '';
    proc.stderr.on('data', (chunk) => {
      const str = chunk.toString();
      stderr += str;
      const match = str.match(/frame=\s*(\d+)/);
      if (match) {
        const current = Math.min(totalFrames, parseInt(match[1], 10));
        job.currentFrame = current;
        job.progress = Math.min(98, Math.round((current / totalFrames) * 98));
        job.message = `Encoding frame ${current}/${totalFrames}`;
      }
    });
    proc.on('close', (code) => {
      fs.unlink(tempTextFile, () => {});
      if (code === 0) resolve();
      else reject(new Error(`FFmpeg render failed (${code}): ${stderr.slice(-400)}`));
    });
    proc.on('error', (err) => {
      fs.unlink(tempTextFile, () => {});
      reject(err);
    });
  });
}

function createJobManager() {
  const jobs = new Map();

  function getCapabilities() {
    return {
      ffmpeg: hasBinary('ffmpeg'),
      chromium: Boolean(getOptionalPuppeteer()),
    };
  }

  function createRenderJob(payload) {
    const aspectRatio = ['16:9', '9:16', '1:1', '4:5'].includes(payload.aspectRatio)
      ? payload.aspectRatio
      : '16:9';
    const quality = ['480p', '720p', '1080p', '4k'].includes(String(payload.quality || '').toLowerCase())
      ? String(payload.quality).toLowerCase()
      : '720p';
    const fps = [24, 30, 60].includes(Number(payload.fps)) ? Number(payload.fps) : 30;
    const durationSec = Math.max(2, Math.min(30, Number(payload.durationSec) || 5));
    const { width, height } = resolveDimensions(aspectRatio, quality);
    const totalFrames = Math.round(fps * durationSec);

    const jobId = crypto.randomUUID ? crypto.randomUUID() : crypto.randomBytes(8).toString('hex');
    const outputPath = path.join(OUTPUT_DIR, `${jobId}.mp4`);

    const job = {
      jobId,
      status: 'queued',
      progress: 0,
      currentFrame: 0,
      totalFrames,
      width,
      height,
      fps,
      durationSec,
      aspectRatio,
      quality,
      message: 'Menyiapkan antrean render Node.js…',
      outputPath,
      fileSizeBytes: 0,
      error: null,
      createdAt: new Date().toISOString(),
    };

    jobs.set(jobId, job);

    setImmediate(async () => {
      job.status = 'rendering';
      job.message = 'Memulai proses render video…';
      try {
        if (!hasBinary('ffmpeg')) {
          throw new Error('FFmpeg tidak ditemukan di PATH server.');
        }

        const options = { width, height, fps, durationSec, quality };
        const combinedHtml = buildCombinedHtml({ ...payload, width, height });

        let usedPuppeteer = false;
        try {
          usedPuppeteer = await renderWithPuppeteer(job, combinedHtml, options);
        } catch (err) {
          console.warn('Puppeteer unavailable or failed, falling back to FFmpeg studio encoder:', err.message);
          usedPuppeteer = false;
        }

        if (!usedPuppeteer) {
          job.message = 'Mengencode video via FFmpeg Studio Engine…';
          await renderWithFfmpegCodeStudio(job, payload, options);
        }

        const stats = fs.statSync(outputPath);
        job.fileSizeBytes = stats.size;
        job.currentFrame = totalFrames;
        job.progress = 100;
        job.status = 'completed';
        job.message = 'Render video MP4 selesai!';
      } catch (err) {
        job.status = 'failed';
        job.error = err.message || 'Render error';
        job.message = `Gagal merender: ${job.error}`;
      }
    });

    return job;
  }

  function getJob(jobId) {
    return jobs.get(jobId) || null;
  }

  function listJobs() {
    return Array.from(jobs.values()).slice(-20).reverse();
  }

  return {
    getCapabilities,
    createRenderJob,
    getJob,
    listJobs,
    resolveDimensions,
  };
}

module.exports = {
  createJobManager,
  resolveDimensions,
  buildCombinedHtml,
};
