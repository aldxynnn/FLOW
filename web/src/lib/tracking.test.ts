import { describe, expect, it } from 'vitest';
import { isTrackingTokenUsable } from './tracking';

describe('Customer tracking links', () => {
  it('renews missing, malformed, expired and nearly expired links', () => {
    expect(isTrackingTokenUsable({ trackingToken: null })).toBe(false);
    for (const expiry of [
      'invalid',
      new Date(0).toISOString(),
      new Date(Date.now() + 30_000).toISOString()
    ]) {
      expect(
        isTrackingTokenUsable({ trackingToken: 'token', trackingTokenExpiresAt: expiry })
      ).toBe(false);
    }
  });

  it('keeps links with no expiry or enough time left', () => {
    expect(isTrackingTokenUsable({ trackingToken: 'token' })).toBe(true);
    expect(
      isTrackingTokenUsable({
        trackingToken: 'token',
        trackingTokenExpiresAt: new Date(Date.now() + 300_000).toISOString()
      })
    ).toBe(true);
  });
});
