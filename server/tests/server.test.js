const test = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const { createApp } = require('../index');

function requestJson(server, method, urlPath, body) {
  return new Promise((resolve, reject) => {
    const addr = server.address();
    const payload = body ? JSON.stringify(body) : null;
    const req = http.request(
      {
        hostname: '127.0.0.1',
        port: addr.port,
        path: urlPath,
        method,
        headers: payload
          ? {
              'Content-Type': 'application/json',
              'Content-Length': Buffer.byteLength(payload),
            }
          : {},
      },
      (res) => {
        const chunks = [];
        res.on('data', (c) => chunks.push(c));
        res.on('end', () => {
          const buf = Buffer.concat(chunks);
          const contentType = res.headers['content-type'] || '';
          resolve({
            status: res.statusCode,
            headers: res.headers,
            body: contentType.includes('application/json') ? JSON.parse(buf.toString('utf8')) : buf,
          });
        });
      }
    );
    req.on('error', reject);
    if (payload) req.write(payload);
    req.end();
  });
}

test('Node.js Code2Video Server health, render, status, and MP4 download', async () => {
  const app = createApp();
  const server = app.listen(0, '127.0.0.1');
  await new Promise((resolve) => server.once('listening', resolve));

  try {
    const health = await requestJson(server, 'GET', '/api/health');
    assert.equal(health.status, 200);
    assert.equal(health.body.ok, true);
    assert.equal(health.body.engines.ffmpeg, true);

    const submit = await requestJson(server, 'POST', '/api/render', {
      title: 'Test Animation',
      html: '<div id="box">Hello Studio</div>',
      css: '#box { color: #22d3ee; font-size: 48px; }',
      js: 'console.log("frame");',
      aspectRatio: '16:9',
      quality: '480p',
      fps: 24,
      durationSec: 2,
    });

    assert.equal(submit.status, 202);
    assert.equal(submit.body.ok, true);
    assert.ok(submit.body.jobId);
    assert.equal(submit.body.width, 854);
    assert.equal(submit.body.height, 480);

    let jobStatus = null;
    for (let i = 0; i < 40; i++) {
      await new Promise((r) => setTimeout(r, 250));
      const poll = await requestJson(server, 'GET', `/api/jobs/${submit.body.jobId}`);
      assert.equal(poll.status, 200);
      jobStatus = poll.body;
      if (jobStatus.status === 'completed' || jobStatus.status === 'failed') break;
    }

    assert.equal(jobStatus.status, 'completed', `Expected completed, got: ${jobStatus.error}`);
    assert.ok(jobStatus.fileSizeBytes > 1000);

    const download = await requestJson(server, 'GET', `/api/jobs/${submit.body.jobId}/download`);
    assert.equal(download.status, 200);
    assert.ok(download.body.length > 1000);
  } finally {
    server.close();
  }
});
