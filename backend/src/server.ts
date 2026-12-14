import { createFirebaseTokenVerifier } from './auth.js';
import { loadConfig } from './config.js';
import { createApp } from './app.js';

const config = loadConfig();
const verifier = createFirebaseTokenVerifier(config);
const app = createApp({ config, verifier });

app.listen(config.port, () => {
  console.info(`SEO Studio AI backend listening on port ${config.port}`);
});
