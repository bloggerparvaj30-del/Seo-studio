export type ProviderType = 'openai' | 'gemini';
export type ResponseFormatType = 'json_article' | 'text_or_html' | 'json';

export interface AiGenerateRequest {
  provider: ProviderType;
  model: string;
  task: string;
  language: 'en' | 'bn';
  systemInstruction: string;
  prompt: string;
  responseFormat: ResponseFormatType;
  targetWordCount?: number | null;
  stream: boolean;
}

export interface StructuredArticlePayload {
  title?: string;
  seoTitle?: string;
  metaDescription?: string;
  slug?: string;
  secondaryKeywords?: string[];
  htmlContent?: string;
  text?: string;
  modelUsed?: string;
}

export const ALLOWED_OPENAI_MODELS = new Set([
  'gpt-4o-mini',
  'gpt-4o',
  'gpt-4.1-mini',
  'gpt-4.1',
  'o4-mini'
]);

export const ALLOWED_GEMINI_MODELS = new Set([
  'gemini-4-hydrogen',
  'gemini-3.8-flash',
  'gemini-3.5-flash-lite',
  'gemini-4-argon',
  'gemini-2.5-flash',
  'gemini-2.5-pro'
]);

export class ValidationError extends Error {
  constructor(
    message: string,
    public readonly code: string = 'invalid_request'
  ) {
    super(message);
    this.name = 'ValidationError';
  }
}

export function validateGenerateRequest(body: unknown, maxPromptChars: number): AiGenerateRequest {
  if (!body || typeof body !== 'object' || Array.isArray(body)) {
    throw new ValidationError('Request body must be a JSON object.');
  }

  const raw = body as Record<string, unknown>;
  const providerRaw = typeof raw.provider === 'string' ? raw.provider.trim().toLowerCase() : '';
  if (providerRaw !== 'openai' && providerRaw !== 'gemini') {
    throw new ValidationError('Unsupported provider. Must be "openai" or "gemini".', 'invalid_provider');
  }
  const provider: ProviderType = providerRaw;

  const model = typeof raw.model === 'string' ? raw.model.trim() : '';
  const allowedModels = provider === 'openai' ? ALLOWED_OPENAI_MODELS : ALLOWED_GEMINI_MODELS;
  if (!model || !allowedModels.has(model)) {
    throw new ValidationError(
      `Unsupported model "${model}" for ${provider}. Allowed: ${Array.from(allowedModels).join(', ')}.`,
      'invalid_model'
    );
  }

  const prompt = typeof raw.prompt === 'string' ? raw.prompt.trim() : '';
  if (!prompt) {
    throw new ValidationError('Prompt must not be empty.', 'empty_prompt');
  }
  if (prompt.length > maxPromptChars) {
    throw new ValidationError(`Prompt exceeds maximum size (${maxPromptChars} characters).`, 'prompt_too_large');
  }

  const systemInstruction = typeof raw.systemInstruction === 'string'
    ? raw.systemInstruction.trim().slice(0, 6000)
    : '';

  const task = typeof raw.task === 'string' && raw.task.trim()
    ? raw.task.trim().slice(0, 64)
    : 'generate_article';

  const langRaw = typeof raw.language === 'string' ? raw.language.trim().toLowerCase() : 'en';
  const language: 'en' | 'bn' = langRaw === 'bn' ? 'bn' : 'en';

  const formatRaw = typeof raw.responseFormat === 'string' ? raw.responseFormat.trim().toLowerCase() : 'json_article';
  const responseFormat: ResponseFormatType =
    formatRaw === 'text_or_html' ? 'text_or_html' : formatRaw === 'json' ? 'json' : 'json_article';

  const targetWordCount = typeof raw.targetWordCount === 'number' && Number.isFinite(raw.targetWordCount)
    ? Math.max(250, Math.min(5000, Math.round(raw.targetWordCount)))
    : null;

  const stream = typeof raw.stream === 'boolean' ? raw.stream : true;

  return {
    provider,
    model,
    task,
    language,
    systemInstruction,
    prompt,
    responseFormat,
    targetWordCount,
    stream
  };
}

export function normalizeStructuredArticleResponse(
  rawText: string,
  modelUsed: string
): StructuredArticlePayload {
  const cleaned = rawText
    .trim()
    .replace(/^```(?:json)?\s*/i, '')
    .replace(/\s*```$/i, '')
    .trim();

  try {
    const parsed = JSON.parse(cleaned) as Record<string, unknown>;
    return {
      title: typeof parsed.title === 'string' ? parsed.title : undefined,
      seoTitle: typeof parsed.seoTitle === 'string' ? parsed.seoTitle : undefined,
      metaDescription: typeof parsed.metaDescription === 'string' ? parsed.metaDescription : undefined,
      slug: typeof parsed.slug === 'string' ? parsed.slug : undefined,
      secondaryKeywords: Array.isArray(parsed.secondaryKeywords)
        ? parsed.secondaryKeywords.filter((x): x is string => typeof x === 'string')
        : undefined,
      htmlContent: typeof parsed.htmlContent === 'string' ? parsed.htmlContent : undefined,
      text: typeof parsed.text === 'string' ? parsed.text : undefined,
      modelUsed
    };
  } catch {
    return {
      text: cleaned,
      modelUsed
    };
  }
}
