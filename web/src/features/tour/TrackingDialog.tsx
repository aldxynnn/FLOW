import { useState, type RefObject } from 'react';
import { ArrowRight, X } from 'lucide-react';

function trackingPath(input: string): string | null {
  const raw = input.trim();
  if (/^[\w~-][\w.~-]*$/.test(raw)) return '/track/' + encodeURIComponent(raw);
  try {
    const url = new URL(raw, window.location.origin);
    const token = url.pathname.match(/^\/track\/([^/]+)\/?$/)?.[1];
    if (!token || url.origin !== window.location.origin) return null;
    const decoded = decodeURIComponent(token);
    return /^[\w~-][\w.~-]*$/.test(decoded) ? '/track/' + encodeURIComponent(decoded) : null;
  } catch {
    return null;
  }
}

export function TrackingDialog({ dialog }: { dialog: RefObject<HTMLDialogElement | null> }) {
  const [invalid, setInvalid] = useState(false);
  return (
    <dialog
      ref={dialog}
      className="track-dialog"
      aria-labelledby="track-heading"
      onClose={() => setInvalid(false)}
    >
      <button
        className="absolute top-6 right-6"
        aria-label="Close"
        onClick={() => dialog.current?.close()}
      >
        <X />
      </button>
      <h2 id="track-heading" className="text-2xl font-extrabold tracking-tight">
        Track shipment
      </h2>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          const path = trackingPath(String(new FormData(e.currentTarget).get('tracking')));
          if (path) window.location.assign(path);
          else setInvalid(true);
        }}
      >
        <label className="block mt-5 text-sm font-semibold" htmlFor="tracking">
          Tracking link or code from your dispatcher
        </label>
        <input
          className="mt-2 w-full border border-flow-border p-3 rounded-lg text-sm"
          type="text"
          required
          name="tracking"
          id="tracking"
          autoComplete="off"
          placeholder="Paste your link or tracking code"
          onChange={() => setInvalid(false)}
        />
        {invalid && (
          <p className="text-flow-danger text-sm mt-2" role="alert">
            Use a tracking link from this site or the code at the end of the link.
          </p>
        )}
        <button className="signal-button mt-5 w-full">
          Track shipment <ArrowRight size={17} />
        </button>
      </form>
      <a
        href="/demo/track/1"
        className="mt-5 block text-center font-semibold text-sm text-flow-accent"
      >
        View a sample shipment
      </a>
    </dialog>
  );
}
