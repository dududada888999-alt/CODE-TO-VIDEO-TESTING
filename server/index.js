const express = require('express');
const cors = require('cors');
const fs = require('fs');
const { createJobManager } = require('./renderEngine');

function createApp() {
  const app = express();
  const jobManager = createJobManager();

  app.use(cors());
  app.use(express.json({ limit: '5mb' }));

  app.get('/', (req, res) => {
    const caps = jobManager.getCapabilities();
    res.type('html').send(`<!DOCTYPE html>
<html>
<head>
  <meta charset="utf-8" />
  <title>Code2Video Node.js Render Server</title>
  <style>
    body { font-family: system-ui, sans-serif; background: #070713; color: #f4f6ff; padding: 32px; max-width: 720px; margin: auto; }
    .card { background: #16182e; border: 1px solid #2c3158; border-radius: 16px; padding: 24px; }
    .badge { display: inline-block; padding: 4px 12px; border-radius: 999px; background: #0d3545; color: #22d3ee; font-weight: 600; font-size: 13px; }
    code { background: #0f1021; padding: 2px 6px; border-radius: 6px; color: #a78bfa; }
  </style>
</head>
<body>
  <div class="card">
    <span class="badge">Code2Video Node.js Server Online</span>
    <h1>Code2Video Render Backend</h1>
    <p>Server Node.js aktif dan siap menerima job render HTML, CSS, dan JavaScript menjadi MP4.</p>
    <ul>
      <li>FFmpeg Engine: <strong>${caps.ffmpeg ? 'Tersedia' : 'Tidak ditemukan'}</strong></li>
      <li>Headless Chromium (Puppeteer): <strong>${caps.chromium ? 'Aktif' : 'Fallback FFmpeg Studio'}</strong></li>
      <li>Health Endpoint: <code>GET /api/health</code></li>
      <li>Render Endpoint: <code>POST /api/render</code></li>
      <li>Job Status: <code>GET /api/jobs/:jobId</code></li>
    </ul>
  </div>
</body>
</html>`);
  });

  app.get('/api/health', (req, res) => {
    const caps = jobManager.getCapabilities();
    res.json({
      ok: true,
      service: 'code2video-node-server',
      version: '1.0.0',
      engines: caps,
      uptimeSec: Math.round(process.uptime()),
    });
  });

  app.post('/api/render', (req, res) => {
    const body = req.body || {};
    const hasCode =
      (body.rawCode && String(body.rawCode).trim().length > 0) ||
      (body.html && String(body.html).trim().length > 0) ||
      (body.css && String(body.css).trim().length > 0) ||
      (body.js && String(body.js).trim().length > 0);

    if (!hasCode) {
      return res.status(400).json({
        ok: false,
        error: 'Kode tidak boleh kosong. Isi HTML, CSS, JS, atau kode tunggal.',
      });
    }

    const job = jobManager.createRenderJob(body);
    return res.status(202).json({
      ok: true,
      jobId: job.jobId,
      status: job.status,
      width: job.width,
      height: job.height,
      fps: job.fps,
      durationSec: job.durationSec,
      totalFrames: job.totalFrames,
      message: job.message,
    });
  });

  app.get('/api/jobs', (req, res) => {
    const list = jobManager.listJobs().map((j) => ({
      jobId: j.jobId,
      status: j.status,
      progress: j.progress,
      width: j.width,
      height: j.height,
      fps: j.fps,
      durationSec: j.durationSec,
      fileSizeBytes: j.fileSizeBytes,
      createdAt: j.createdAt,
      downloadUrl: j.status === 'completed' ? `/api/jobs/${j.jobId}/download` : null,
    }));
    res.json({ ok: true, jobs: list });
  });

  app.get('/api/jobs/:jobId', (req, res) => {
    const job = jobManager.getJob(req.params.jobId);
    if (!job) {
      return res.status(404).json({ ok: false, error: 'Job tidak ditemukan' });
    }
    return res.json({
      ok: true,
      jobId: job.jobId,
      status: job.status,
      progress: job.progress,
      currentFrame: job.currentFrame,
      totalFrames: job.totalFrames,
      width: job.width,
      height: job.height,
      fps: job.fps,
      durationSec: job.durationSec,
      message: job.message,
      fileSizeBytes: job.fileSizeBytes,
      error: job.error,
      downloadUrl: job.status === 'completed' ? `/api/jobs/${job.jobId}/download` : null,
    });
  });

  app.get('/api/jobs/:jobId/download', (req, res) => {
    const job = jobManager.getJob(req.params.jobId);
    if (!job) {
      return res.status(404).json({ ok: false, error: 'Job tidak ditemukan' });
    }
    if (job.status !== 'completed' || !fs.existsSync(job.outputPath)) {
      return res.status(409).json({ ok: false, error: 'Video belum selesai dirender' });
    }
    res.setHeader('Content-Type', 'video/mp4');
    res.setHeader('Content-Disposition', `attachment; filename="code2video_${job.jobId.slice(0, 8)}.mp4"`);
    return fs.createReadStream(job.outputPath).pipe(res);
  });

  return app;
}

if (require.main === module) {
  const PORT = Number(process.env.PORT) || 3000;
  const HOST = process.env.HOST || '0.0.0.0';
  const app = createApp();
  app.listen(PORT, HOST, () => {
    console.log(`Code2Video Node.js Server listening at http://${HOST}:${PORT}`);
  });
}

module.exports = { createApp };
