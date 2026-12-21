import type maplibregl from 'maplibre-gl';
import type { StyleSpecification } from 'maplibre-gl';

/**
 * Clean 2D OpenFreeMap vector style with warm ceramic base tinting (no API key required).
 */
export const FLOW_VECTOR_STYLE_URL = 'https://tiles.openfreemap.org/styles/positron';

export const FLOW_MAP_STYLE: StyleSpecification = {
  version: 8,
  sources: {
    osm: {
      type: 'raster',
      tiles: ['https://tile.openstreetmap.org/{z}/{x}/{y}.png'],
      tileSize: 256,
      maxzoom: 19,
      attribution: '© OpenStreetMap contributors'
    }
  },
  layers: [
    {
      id: 'osm-tiles',
      type: 'raster',
      source: 'osm'
    }
  ]
};

/**
 * Applies warm ceramic tinting to base vector layers while keeping the map crisp, flat 2D, and fast.
 */
export function applyCeramicMapStyle(map: maplibregl.Map): void {
  try {
    const style = map.getStyle();
    if (!style || !style.sources || !style.sources.openmaptiles) return;

    if (map.getLayer('background')) {
      map.setPaintProperty('background', 'background-color', '#f7f3ee');
    }
    if (map.getLayer('water')) {
      map.setPaintProperty('water', 'fill-color', '#e1f0f5');
    }
  } catch {
    // Gracefully skip tinting if style schema differs or raster fallback is active
  }
}

export const DEFAULT_MAP_CENTER: [number, number] = [106.8768, -6.225]; // Greater Jakarta – Cikarang corridor
export const DEFAULT_MAP_ZOOM = 11.5;
