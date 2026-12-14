import cors from 'cors';
import express, { type Request, type Response } from 'express';
import { createAuthMiddleware, type AuthenticatedRequest, type TokenVerifier } from './auth.js';
import type { BackendConfig } from './config.js';
import { generateWithGemini } from './providers/gemini.js';
import { generateWithOpenAi, UpstreamProviderError } from './providers/openai.js';
import { UserRateLimiter } from './rateLimit.js';
import { ValidationError, validateGenerateRequest } from './validators.js';

export interface AppDependencies {
  config: BackendConfig;
  verifier: TokenVerifier;
  fetchImpl?: typeof fetch;
}

export function createApp({ config, verifier, fetchImpl }: AppDependencies) {
  const app = express();
  const rateLimiter = new UserRateLimiter(config.rateLimitMaxPerMin, config.dailyLimitPerUser);

  app.disable('x-powered-by');
  app.use(express.json({ limit: '64kb' }));

  app.use(
    cors({
      origin(origin, callback) {
        // Native Android clients typically omit the Origin header
        if (!origin) {
          callback(null, true);
          return;
        }
        if (config.allowedOrigins.includes(origin)) {
          callback(null, true);
          return;
        }
        callback(new Error('Origin not allowed by CORS'));
      },
      methods: ['GET', 'POST', 'OPTIONS'],
      allowedHeaders: ['Content-Type', 'Authorization', 'Accept', 'X-Firebase-AppCheck']
    })
  );

  app.get('/health', (_req: Request, res: Response) => {
    res.status(200).json({
      status: 'ok',
      providers: {
        openaiConfigured: Boolean(config.openAiApiKey),
        geminiConfigured: Boolean(config.geminiApiKey)
      },
      appCheckRequired: config.requireAppCheck
    });
  });

  const requireAuth = createAuthMiddleware(config, verifier);

  app.post('/v1/ai/generate', requireAuth, async (req: AuthenticatedRequest, res: Response) => {
    const uid = req.uid;
    if (!uid) {
      res.status(401).json({ error: 'unauthenticated', message: 'Missing authenticated user ID.' });
      return;
    }

    const limitStatus = rateLimiter.consume(uid);
    if (!limitStatus.allowed) {
      res.setHeader('Retry-After', String(limitStatus.retryAfterSec));
      res.status(429).json({
        error: 'rate_limit',
        message: limitStatus.reason ?? 'Too many requests.'
      });
      return;
    }

    let validated;
    try {
      validated = validateGenerateRequest(req.body, config.maxPromptChars);
    } catch (err) {
      if (err instanceof ValidationError) {
        res.status(400).json({ error: err.code, message: err.message });
        return;
      }
      res.status(400).json({ error: 'invalid_request', message: 'Invalid request payload.' });
      return;
    }

    const acceptHeader = req.header('accept') ?? '';
    const wantsSse = validated.stream && acceptHeader.includes('text/event-stream');
    const abortController = new AbortController();
    req.on('close', () => {
      if (!res.writableEnded) {
        abortController.abort();
      }
    });

    if (wantsSse) {
      res.status(200);
      res.setHeader('Content-Type', 'text/event-stream; charset=utf-8');
      res.setHeader('Cache-Control', 'no-cache, no-transform');
      res.setHeader('Connection', 'keep-alive');
      res.flushHeaders?.();
    }

    const sendSse = (payload: Record<string, unknown>) => {
      if (!res.writableEnded) {
        res.write(`data: ${JSON.stringify(payload)}\n\n`);
      }
    };

    try {
      const result =
        validated.provider === 'openai'
          ? await generateWithOpenAi(validated, {
              apiKey: config.openAiApiKey,
              maxOutputTokens: config.maxOutputTokens,
              fetchImpl,
              signal: abortController.signal,
              onDelta: wantsSse ? (delta) => sendSse({ type: 'delta', delta }) : undefined
            })
          : await generateWithGemini(validated, {
              apiKey: config.geminiApiKey,
              maxOutputTokens: config.maxOutputTokens,
              fetchImpl,
              signal: abortController.signal,
              onDelta: wantsSse ? (delta) => sendSse({ type: 'delta', delta }) : undefined
            });

      if (wantsSse) {
        sendSse({
          type: 'done',
          modelUsed: result.modelUsed ?? validated.model,
          result
        });
        res.write('data: [DONE]\n\n');
        res.end();
      } else {
        res.status(200).json(result);
      }
    } catch (err) {
      if (abortController.signal.aborted) {
        res.end();
        return;
      }
      const status = err instanceof UpstreamProviderError ? err.statusCode : 500;
      const code = err instanceof UpstreamProviderError ? err.code : 'internal_error';
      const message = err instanceof UpstreamProviderError ? err.message : 'AI generation failed.';

      // Log only safe operational metadata (never prompt, article text, or credentials)
      console.error('[ai-generate-error]', { uid, provider: validated.provider, model: validated.model, status, code });

      if (wantsSse) {
        sendSse({ type: 'error', error: code, message });
        res.end();
      } else {
        res.status(status).json({ error: code, message });
      }
    }
  });

  // Error fallback handler (e.g., CORS / malformed JSON)
  app.use((err: Error, _req: Request, res: Response, _next: express.NextFunction) => {
    if (err.message === 'Origin not allowed by CORS') {
      res.status(403).json({ error: 'cors_forbidden', message: 'Origin is not permitted.' });
      return;
    }
    res.status(400).json({ error: 'bad_request', message: 'Malformed request.' });
  });

  return app;
}
