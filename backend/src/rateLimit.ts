export class UserRateLimiter {
  private readonly minuteBuckets = new Map<string, number[]>();
  private readonly dailyCounts = new Map<string, { dayKey: string; count: number }>();

  constructor(
    private readonly maxPerMinute: number,
    private readonly maxPerDay: number
  ) {}

  consume(uid: string, nowMs: number = Date.now()): { allowed: boolean; retryAfterSec: number; reason?: string } {
    const cutoff = nowMs - 60_000;
    const timestamps = (this.minuteBuckets.get(uid) ?? []).filter((t) => t > cutoff);
    if (timestamps.length >= this.maxPerMinute) {
      const oldest = timestamps[0] ?? nowMs;
      const retryAfterSec = Math.max(1, Math.ceil((oldest + 60_000 - nowMs) / 1000));
      return {
        allowed: false,
        retryAfterSec,
        reason: `Per-minute rate limit (${this.maxPerMinute}/min) exceeded.`
      };
    }

    const dayKey = new Date(nowMs).toISOString().slice(0, 10);
    const existingDaily = this.dailyCounts.get(uid);
    const currentDailyCount = existingDaily && existingDaily.dayKey === dayKey ? existingDaily.count : 0;
    if (currentDailyCount >= this.maxPerDay) {
      return {
        allowed: false,
        retryAfterSec: 3600,
        reason: `Daily usage limit (${this.maxPerDay}/day) reached.`
      };
    }

    timestamps.push(nowMs);
    this.minuteBuckets.set(uid, timestamps);
    this.dailyCounts.set(uid, { dayKey, count: currentDailyCount + 1 });

    // Opportunistic prune to bound memory
    if (this.minuteBuckets.size > 5000) {
      for (const [key, list] of this.minuteBuckets.entries()) {
        if (list.every((t) => t <= cutoff)) this.minuteBuckets.delete(key);
      }
    }

    return { allowed: true, retryAfterSec: 0 };
  }
}
