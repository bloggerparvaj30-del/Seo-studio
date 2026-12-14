import type { NextFunction, Request, Response } from 'express';
import { applicationDefault, getApps, initializeApp } from 'firebase-admin/app';
import { getAppCheck } from 'firebase-admin/app-check';
import { getAuth } from 'firebase-admin/auth';
import type { BackendConfig } from './config.js';

export interface AuthenticatedRequest extends Request {
  uid?: string;
}

export interface TokenVerifier {
  verifyIdToken(idToken: string): Promise<{ uid: string }>;
  verifyAppCheckToken?(appCheckToken: string): Promise<void>;
}

export function createFirebaseTokenVerifier(config: BackendConfig): TokenVerifier {
  if (getApps().length === 0) {
    initializeApp({
      credential: applicationDefault(),
      ...(config.firebaseProjectId ? { projectId: config.firebaseProjectId } : {})
    });
  }
  const auth = getAuth();
  const appCheck = getAppCheck();

  return {
    async verifyIdToken(idToken: string) {
      const decoded = await auth.verifyIdToken(idToken, true);
      return { uid: decoded.uid };
    },
    async verifyAppCheckToken(appCheckToken: string) {
      await appCheck.verifyToken(appCheckToken);
    }
  };
}

export function createAuthMiddleware(
  config: BackendConfig,
  verifier: TokenVerifier
) {
  return async (req: AuthenticatedRequest, res: Response, next: NextFunction) => {
    const authHeader = req.header('authorization') ?? '';
    const match = authHeader.match(/^Bearer\s+(.+)$/i);
    if (!match || !match[1]) {
      res.status(401).json({
        error: 'unauthenticated',
        message: 'Missing or invalid Authorization Bearer token.'
      });
      return;
    }

    try {
      const verified = await verifier.verifyIdToken(match[1].trim());
      req.uid = verified.uid;
    } catch {
      res.status(401).json({
        error: 'invalid_token',
        message: 'Firebase ID token verification failed or token expired.'
      });
      return;
    }

    if (config.requireAppCheck && verifier.verifyAppCheckToken) {
      const appCheckHeader = req.header('x-firebase-appcheck') ?? '';
      if (!appCheckHeader.trim()) {
        res.status(401).json({
          error: 'missing_app_check',
          message: 'Missing Firebase App Check token.'
        });
        return;
      }
      try {
        await verifier.verifyAppCheckToken(appCheckHeader.trim());
      } catch {
        res.status(403).json({
          error: 'invalid_app_check',
          message: 'Firebase App Check verification failed.'
        });
        return;
      }
    }

    next();
  };
}
