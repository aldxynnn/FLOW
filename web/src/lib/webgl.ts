export interface WebGLCapability {
  supported: boolean;
  reason?: string;
}

let cachedCapability: WebGLCapability | null = null;

/**
 * Safely probes WebGL2 / WebGL1 availability without throwing in headless
 * browsers, jsdom, or corporate laptops with disabled hardware acceleration.
 */
export function detectWebGLCapability(forceRefresh = false): WebGLCapability {
  if (cachedCapability && !forceRefresh) {
    return cachedCapability;
  }

  if (typeof window === 'undefined' || typeof document === 'undefined') {
    cachedCapability = { supported: false, reason: 'No browser DOM environment' };
    return cachedCapability;
  }

  try {
    const canvas = document.createElement('canvas');
    if (typeof canvas.getContext !== 'function') {
      cachedCapability = { supported: false, reason: 'Canvas context API unavailable' };
      return cachedCapability;
    }

    const contextOptions: WebGLContextAttributes = {
      failIfMajorPerformanceCaveat: false
    };

    const gl =
      canvas.getContext('webgl2', contextOptions) ||
      canvas.getContext('webgl', contextOptions) ||
      canvas.getContext('experimental-webgl', contextOptions);

    if (!gl) {
      cachedCapability = {
        supported: false,
        reason: 'Hardware or software WebGL context could not be initialized'
      };
      return cachedCapability;
    }

    // Release probe context promptly to avoid exhausting browser WebGL context slots.
    const loseExt = (gl as WebGLRenderingContext).getExtension?.('WEBGL_lose_context');
    loseExt?.loseContext();

    cachedCapability = { supported: true };
    return cachedCapability;
  } catch (err) {
    cachedCapability = {
      supported: false,
      reason: err instanceof Error ? err.message : 'WebGL initialization failed'
    };
    return cachedCapability;
  }
}

export function resetWebGLCapabilityCacheForTests(): void {
  cachedCapability = null;
}
