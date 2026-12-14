import type { AiGenerateRequest, StructuredArticlePayload } from '../validators.js';
import { normalizeStructuredArticleResponse } from '../validators.js';

export class UpstreamProviderError extends Error {
  constructor(
    public readonly statusCode: number,
    public readonly code: string,
    message: string
  ) {
    super(message);
    this.name = 'UpstreamProviderError';
  }
}

export interface OpenAiExecutionOptions {
  apiKey: string;
  maxOutputTokens: number;
  fetchImpl?: typeof fetch;
  onDelta?: (delta: string) => void;
  signal?: AbortSignal;
}

export async function generateWithOpenAi(
  request: AiGenerateRequest,
  options: OpenAiExecutionOptions
): Promise<StructuredArticlePayload> {
  if (!options.apiKey) {
    throw new UpstreamProviderError(
      503,
      'provider_unconfigured',
      'OPENAI_API_KEY is not configured on the backend server.'
    );
  }

  const fetchFn = options.fetchImpl ?? fetch;
  const isStructuredJson = request.responseFormat === 'json_article' || request.responseFormat === 'json';
  const isReasoningModel = request.model.startsWith('o4');

  const systemContent = isStructuredJson
    ? `${request.systemInstruction}\nReturn a single valid JSON object with keys: title, seoTitle, metaDescription, slug, secondaryKeywords (array of strings), htmlContent.`
    : request.systemInstruction;

  const payload: Record<string, unknown> = {
    model: request.model,
    messages: [
      { role: 'system', content: systemContent },
      { role: 'user', content: request.prompt }
    ],
    stream: Boolean(options.onDelta)
  };

  if (isReasoningModel) {
    payload.max_completion_tokens = options.maxOutputTokens;
  } else {
    payload.max_tokens = options.maxOutputTokens;
  }

  if (isStructuredJson) {
    payload.response_format = { type: 'json_object' };
  }

  const response = await fetchFn('https://api.openai.com/v1/chat/completions', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${options.apiKey}`
    },
    body: JSON.stringify(payload),
    signal: options.signal
  });

  if (!response.ok) {
    const status = response.status;
    if (status === 429) {
      throw new UpstreamProviderError(429, 'rate_limited', 'OpenAI rate limit or quota exceeded.');
    }
    if (status === 401 || status === 403) {
      throw new UpstreamProviderError(502, 'upstream_auth_error', 'Backend OpenAI credential rejected.');
    }
    throw new UpstreamProviderError(status >= 500 ? 503 : 400, 'upstream_error', `OpenAI request failed (${status}).`);
  }

  const contentType = response.headers.get('content-type') ?? '';
  if (options.onDelta && contentType.includes('text/event-stream') && response.body) {
    const fullText = await consumeOpenAiSse(response.body, options.onDelta);
    return isStructuredJson
      ? normalizeStructuredArticleResponse(fullText, request.model)
      : { text: fullText, modelUsed: request.model };
  }

  const data = (await response.json()) as {
    choices?: Array<{ message?: { content?: string } }>;
    model?: string;
  };
  const content = data.choices?.[0]?.message?.content?.trim() ?? '';
  if (!content) {
    throw new UpstreamProviderError(502, 'empty_response', 'OpenAI returned an empty completion.');
  }
  const modelUsed = data.model ?? request.model;
  return isStructuredJson
    ? normalizeStructuredArticleResponse(content, modelUsed)
    : { text: content, modelUsed };
}

async function consumeOpenAiSse(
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
      if (dataStr === '[DONE]') return assembled;
      try {
        const parsed = JSON.parse(dataStr) as {
          choices?: Array<{ delta?: { content?: string } }>;
        };
        const delta = parsed.choices?.[0]?.delta?.content;
        if (delta) {
          assembled += delta;
          onDelta(delta);
        }
      } catch {
        // Ignore non-JSON keepalives
      }
    }
  }
  return assembled;
}
