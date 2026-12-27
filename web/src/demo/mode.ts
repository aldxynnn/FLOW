// /demo is a separate document and never shares a session or query client with the console.
export const demoMode = /^\/demo(?:\/track\/\d+)?\/?$/.test(window.location.pathname);

export function trackingUrl(token: string) {
  return (demoMode ? '/demo/track/' : '/track/') + encodeURIComponent(token);
}
