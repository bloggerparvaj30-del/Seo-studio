import assert from 'node:assert/strict';
import type { AddressInfo } from 'node:net';
import test from 'node:test';
import { createApp } from './app.js';
import type { TokenVerifier } from './auth.js';
import type { BackendConfig } from './config.js';

function createTestConfig(overrides: Partial<BackendConfig> = {}): BackendConfig {
  return {
    port: 0,
    openAiApiKey: 'test-openai-key',
    geminiApiKey: 'test-gemini-key',
    requireAppCheck: false,
    allowedOrigins: ['https://trusted.example.com'],
    rateLimitMaxPerMin: 3,
    dailyLimitPerUser: 50,
    maxPromptChars: 5000,
    maxOutputTokens: 2048,
    firebaseProjectId: 'test-project',
    ...overrides
  };
}

const fakeVerifier: TokenVerifier = {
  async verifyIdToken(token: string) {
    if (token === 'valid-token') return { uid: 'user-123' };
    throw new Error('Invalid token');
  },
  async verifyAppCheckToken(token: string) {
    if (token !== 'valid-app-check') throw new Error('Invalid app check');
  }
};

async function startServer(
  config: BackendConfig,
  fetchImpl?: typeof fetch
): Promise<{ baseUrl: string; close: () => Promise<void> }> {
  const app = createApp({ config, verifier: fakeVerifier, fetchImpl });
  const server = app.listen(0);
  await new Promise<void>((resolve) => server.once('listening', resolve));
  const address = server.address() as AddressInfo;
  return {
    baseUrl: `http://127.0.0.1:${address.port}`,
    close: () => new Promise((resolve, reject) => server.close((err) => (err ? reject(err) : resolve())))
  };
}

test('GET /health returns readiness without secrets', async () => {
  const srv = await startServer(createTestConfig());
  try {
    const res = await fetch(`${srv.baseUrl}/health`);
    assert.equal(res.status, 200);
    const json = (await res.json()) as { status: string; providers: { openaiConfigured: boolean } };
    assert.equal(json.status, 'ok');
    assert.equal(json.providers.openaiConfigured, true);
  } finally {
    await srv.close();
  }
});

test('POST /v1/ai/generate rejects missing or invalid bearer tokens with 401', async () => {
  const srv = await startServer(createTestConfig());
  try {
    const missing = await fetch(`${srv.baseUrl}/v1/ai/generate`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ provider: 'openai', model: 'gpt-4o-mini', prompt: 'Hi' })
    });
    assert.equal(missing.status, 401);

    const invalid = await fetch(`${srv.baseUrl}/v1/ai/generate`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer bad-token' },
      body: JSON.stringify({ provider: 'openai', model: 'gpt-4o-mini', prompt: 'Hi' })
    });
    assert.equal(invalid.status, 401);
  } finally {
    await srv.close();
  }
});

test('POST /v1/ai/generate enforces App Check when required', async () => {
  const srv = await startServer(createTestConfig({ requireAppCheck: true }));
  try {
    const res = await fetch(`${srv.baseUrl}/v1/ai/generate`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer valid-token' },
      body: JSON.stringify({ provider: 'openai', model: 'gpt-4o-mini', prompt: 'Hi' })
    });
    assert.equal(res.status, 401);
  } finally {
    await srv.close();
  }
});

test('POST /v1/ai/generate proxies OpenAI JSON responses, SSE streaming, and rate limiting', async () => {
  const mockedFetch: typeof fetch = async (input, init) => {
    const url = String(input);
    const body = JSON.parse(String(init?.body ?? '{}')) as { stream?: boolean };
    assert.ok(url.includes('api.openai.com'));

    if (body.stream) {
      const encoder = new TextEncoder();
      const stream = new ReadableStream({
        start(controller) {
          controller.enqueue(encoder.encode('data: {"choices":[{"delta":{"content":"Hello "}}]}\n\n'));
          controller.enqueue(encoder.encode('data: {"choices":[{"delta":{"content":"SEO World"}}]}\n\n'));
          controller.enqueue(encoder.encode('data: [DONE]\n\n'));
          controller.close();
        }
      });
      return new Response(stream, { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
    }

    return new Response(
      JSON.stringify({
        model: 'gpt-4o-mini',
        choices: [{ message: { content: JSON.stringify({ title: 'SEO Guide', htmlContent: '<p>Body</p>' }) } }]
      }),
      { status: 200, headers: { 'Content-Type': 'application/json' } }
    );
  };

  const srv = await startServer(createTestConfig({ rateLimitMaxPerMin: 2 }), mockedFetch);
  try {
    // 1. Unary JSON request
    const r1 = await fetch(`${srv.baseUrl}/v1/ai/generate`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer valid-token' },
      body: JSON.stringify({
        provider: 'openai',
        model: 'gpt-4o-mini',
        prompt: 'Write SEO guide',
        responseFormat: 'json_article',
        stream: false
      })
    });
    assert.equal(r1.status, 200);
    const json1 = (await r1.json()) as { title: string; modelUsed: string };
    assert.equal(json1.title, 'SEO Guide');
    assert.equal(json1.modelUsed, 'gpt-4o-mini');

    // 2. Real SSE stream request
    const r2 = await fetch(`${srv.baseUrl}/v1/ai/generate`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
        Authorization: 'Bearer valid-token'
      },
      body: JSON.stringify({
        provider: 'openai',
        model: 'gpt-4o-mini',
        prompt: 'Rewrite this',
        responseFormat: 'text_or_html',
        stream: true
      })
    });
    assert.equal(r2.status, 200);
    assert.ok((r2.headers.get('content-type') ?? '').includes('text/event-stream'));
    const sseText = await r2.text();
    assert.ok(sseText.includes('"delta":"Hello "'));
    assert.ok(sseText.includes('"type":"done"'));
    assert.ok(sseText.includes('Hello SEO World'));

    // 3. Per-minute rate limit triggers 429 on 3rd request
    const r3 = await fetch(`${srv.baseUrl}/v1/ai/generate`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer valid-token' },
      body: JSON.stringify({ provider: 'openai', model: 'gpt-4o-mini', prompt: 'Hello' })
    });
    assert.equal(r3.status, 429);
  } finally {
    await srv.close();
  }
});
