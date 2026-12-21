export interface GeocodedPlace {
  label: string;
  latitude: number;
  longitude: number;
}

interface NominatimItem {
  display_name?: string;
  name?: string;
  lat?: string;
  lon?: string;
}

function compactPlaceName(item: NominatimItem): string {
  const display = (item.display_name || item.name || '').trim();
  const parts = display
    .split(',')
    .map((p) => p.trim())
    .filter(Boolean);
  if (parts.length <= 3) return display.slice(0, 120);
  return parts.slice(0, 3).join(', ').slice(0, 120);
}

/**
 * Resolves a human-entered address or city name (e.g. "Bandung" or "Tanjung Priok")
 * into real coordinates using OpenStreetMap Nominatim (no API key required).
 */
export async function searchLocations(
  query: string,
  signal?: AbortSignal
): Promise<GeocodedPlace[]> {
  const trimmed = query.trim();
  if (trimmed.length < 2) return [];

  const params = new URLSearchParams({
    format: 'json',
    limit: '5',
    q: trimmed
  });

  const res = await fetch(
    `https://nominatim.openstreetmap.org/search?${params.toString()}`,
    {
      signal,
      headers: {
        Accept: 'application/json'
      }
    }
  );

  if (!res.ok) {
    throw new Error(`Location search failed (${res.status})`);
  }

  const raw = (await res.json()) as NominatimItem[];
  if (!Array.isArray(raw)) return [];

  return raw
    .map((item) => {
      const lat = Number(item.lat);
      const lng = Number(item.lon);
      const label = compactPlaceName(item);
      if (!label || !Number.isFinite(lat) || !Number.isFinite(lng)) return null;
      return {
        label,
        latitude: Number(lat.toFixed(5)),
        longitude: Number(lng.toFixed(5))
      };
    })
    .filter((entry): entry is GeocodedPlace => entry !== null);
}
