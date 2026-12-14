# SEO Studio AI Backend Proxy

Secure TypeScript Node.js service for proxying OpenAI and Gemini requests from the **SEO Studio** Android app without ever embedding private API keys in the APK.

## Features
- **Firebase Auth Verification**: Validates `Authorization: Bearer <Firebase ID Token>` on every `POST /v1/ai/generate` call using `firebase-admin/auth`.
- **Optional Firebase App Check Enforcement**: Set `REQUIRE_APP_CHECK=true` to require `X-Firebase-AppCheck`.
- **Strict Validation & Rate Limiting**: Validates provider, allowed model IDs, prompt size (`MAX_PROMPT_CHARS`), and enforces per-user per-minute + daily quotas (`429 Retry-After`).
- **Real SSE Streaming + JSON Fallback**: Emits incremental `text/event-stream` (`data: {"type":"delta","delta":"..."}`) chunks when requested, ending with `data: {"type":"done","result":{...}}`.
- **Zero Sensitive Logging**: Prompts, generated article text, and API keys are never written to logs.

## API Contract

### `GET /health`
Returns server status and configured provider readiness.

### `POST /v1/ai/generate`
Headers:
- `Authorization: Bearer <firebase-id-token>`
- `Accept: text/event-stream, application/json`
- `X-Firebase-AppCheck: <token>` *(required when `REQUIRE_APP_CHECK=true`)*

Request Body:
```json
{
  "provider": "openai | gemini",
  "model": "gpt-4o-mini | gemini-4-hydrogen | ...",
  "task": "generate_article",
  "language": "en | bn",
  "systemInstruction": "...",
  "prompt": "...",
  "responseFormat": "json_article | text_or_html",
  "targetWordCount": 1500,
  "stream": true
}
```

## Deploy to Google Cloud Run
```bash
cd backend
npm install
npm test
gcloud run deploy seo-studio-ai-backend \
  --source . \
  --region us-central1 \
  --allow-unauthenticated \
  --set-secrets OPENAI_API_KEY=openai-api-key:latest,GEMINI_API_KEY=gemini-api-key:latest \
  --set-env-vars REQUIRE_APP_CHECK=true
```
After deployment completes, paste `https://<your-cloud-run-url>/v1/ai/generate` into **Settings → AI Writer & Assistant Settings → HTTPS Backend Endpoint URL** inside the Android app.
