import type { AiGenerateRequest, StructuredArticlePayload } from '../validators.js';
import { normalizeStructuredArticleResponse } from '../validators.js';
import { UpstreamProviderError } from './openai.js';

export interface GeminiExecutionOptions {
  apiKey: string;
  maxOutputTokens: number;
  fetchImpl?: typeof fetch;
  onDelta?: (delta: string) => void;
  signal?: AbortSignal;
}

export async function generateWithGemini(
  request: AiGenerateRequest,
  options: GeminiExecutionOptions
): Promise<StructuredArticlePayload> {
  if (!options.apiKey) {
    throw new UpstreamProviderError(
      503,
      'provider_unconfigured',
      'GEMINI_API_KEY is not configured on the backend server.'
    );
  }

  const fetchFn = options.fetchImpl ?? fetch;
  const isStructuredJson = request.responseFormat === 'json_article' || request.responseFormat === 'json';
  const useStream = Boolean(options.onDelta);

  const method = useStream ? 'streamGenerateContent?alt=sse' : 'generateContent';
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(request.model)}:${method}`;

  const generationConfig: Record<string, unknown> = {
    maxOutputTokens: options.maxOutputTokens
  };
  if (isStructuredJson) {
    generationConfig.responseMimeType = 'application/json';
    generationConfig.responseSchema = {
      type: 'OBJECT',
      required: ['title', 'seoTitle', 'metaDescription', 'slug', 'secondaryKeywords', 'htmlContent'],
      properties: {
        title: { type: 'STRING' },
        seoTitle: { type: 'STRING' },
        metaDescription: { type: 'STRING' },
        slug: { type: 'STRING' },
        secondaryKeywords: { type: 'ARRAY', items: { type: 'STRING' } },
        htmlContent: { type: 'STRING' }
      }
    };
  }

  const payload = {
    systemInstruction: {
      parts: [{ text: request.systemInstruction }]
    },
    contents: [
      {
        role: 'user',
        parts: [{ text: request.prompt }]
      }
    ],
    generationConfig
  };

  const response = await fetchFn(url, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'x-goog-api-key': options.apiKey
    },
    body: JSON.stringify(payload),
    signal: options.signal
  });

  if (!response.ok) {
    const status = response.status;
    if (status === 429) {
      throw new UpstreamProviderError(429, 'rate_limited', 'Gemini rate limit or quota exceeded.');
    }
    if (status === 401 || status === 403) {
      throw new UpstreamProviderError(502, 'upstream_auth_error', 'Backend Gemini credential rejected.');
    }
    throw new UpstreamProviderError(status >= 500 ? 503 : 400, 'upstream_error', `Gemini request failed (${status}).`);
  }

  const contentType = response.headers.get('content-type') ?? '';
  if (useStream && contentType.includes('text/event-stream') && response.body) {
    const fullText = await consumeGeminiSse(response.body, options.onDelta!);
    return isStructuredJson
      ? normalizeStructuredArticleResponse(fullText, request.model)
      : { text: fullText, modelUsed: request.model };
  }

  const data = (await response.json()) as {
    candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }>;
  };
  const text = data.candidates?.[0]?.content?.parts?.map((p) => p.text ?? '').join('')?.trim() ?? '';
  if (!text) {
    throw new UpstreamProviderError(502, 'empty_response', 'Gemini returned an empty completion.');
  }
  return isStructuredJson
    ? normalizeStructuredArticleResponse(text, request.model)
    : { text, modelUsed: request.model };
}

async function consumeGeminiSse(
  stream: ReadableStream<Uint8Array>,
  onDelta: (delta: string) => void
): Promise<string> {
  const reader = stream.getReader();
  const decoder = new TextDecoder('utf-8');
  let buffer = '';
  let assembled = '';

  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });

    let newlineIndex: number;
    while ((newlineIndex = buffer.indexOf('\n')) >= 0) {
      const line = buffer.slice(0, newlineIndex).trim();
      buffer = buffer.slice(newlineIndex + 1);
      if (!line.startsWith('data:')) continue;
      const dataStr = line.slice(5).trim();
      if (!dataStr || dataStr === '[DONE]') continue;
      try {
        const parsed = JSON.parse(dataStr) as {
          candidates?: Array<{ content?: { parts?: Array<{ text?: string }> } }>;
        };
        const delta = parsed.candidates?.[0]?.content?.parts?.map((p) => p.text ?? '').join('') ?? '';
        if (delta) {
          assembled += delta;
          onDelta(delta);
        }
      } catch {
        // Ignore partial non-JSON chunks
      }
    }
  }
  return assembled;
}
