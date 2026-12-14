export interface BackendConfig {
  port: number;
  openAiApiKey: string;
  geminiApiKey: string;
  requireAppCheck: boolean;
  allowedOrigins: string[];
  rateLimitMaxPerMin: number;
  dailyLimitPerUser: number;
  maxPromptChars: number;
  maxOutputTokens: number;
  firebaseProjectId: string;
}

export function loadConfig(): BackendConfig {
  const allowedOrigins = (process.env.ALLOWED_ORIGINS ?? '')
    .split(',')
    .map((s) => s.trim())
    .filter((s) => s.length > 0);

  return {
    port: Number.parseInt(process.env.PORT ?? '8080', 10) || 8080,
    openAiApiKey: (process.env.OPENAI_API_KEY ?? '').trim(),
    geminiApiKey: (process.env.GEMINI_API_KEY ?? '').trim(),
    requireAppCheck: (process.env.REQUIRE_APP_CHECK ?? 'false').toLowerCase() === 'true',
    allowedOrigins,
    rateLimitMaxPerMin: Number.parseInt(process.env.RATE_LIMIT_MAX_PER_MIN ?? '20', 10) || 20,
    dailyLimitPerUser: Number.parseInt(process.env.DAILY_LIMIT_PER_USER ?? '150', 10) || 150,
    maxPromptChars: Number.parseInt(process.env.MAX_PROMPT_CHARS ?? '32000', 10) || 32000,
    maxOutputTokens: Number.parseInt(process.env.MAX_OUTPUT_TOKENS ?? '8192', 10) || 8192,
    firebaseProjectId: (process.env.FIREBASE_PROJECT_ID ?? '').trim()
  };
}
