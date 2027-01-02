import 'maplibre-gl/dist/maplibre-gl.css';
import type maplibregl from 'maplibre-gl';
import type { StyleSpecification } from 'maplibre-gl';

/**
 * Bright, high-contrast commercial vector style with OpenMapTiles building geometry
 * for MapLibre 3D building extrusions (no API key required).
 */
export const FLOW_3D_VECTOR_STYLE_URL = 'https://tiles.openfreemap.org/styles/positron';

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
 * Adds a clean, commercial-grade 3D building extrusion layer if the loaded vector style
 * exposes an `openmaptiles` source. Safe no-op on raster fallback styles.
 */
export function ensure3DBuildingsLayer(map: maplibregl.Map): void {
  try {
    if (map.getLayer('flow-3d-buildings')) return;
    const style = map.getStyle();
    if (!style || !style.sources || !style.sources.openmaptiles) return;

    const firstSymbolId = style.layers?.find(
      (layer) => layer.type === 'symbol' && 'layout' in layer && layer.layout && 'text-field' in layer.layout
    )?.id;

    map.addLayer(
      {
        id: 'flow-3d-buildings',
        source: 'openmaptiles',
        'source-layer': 'building',
        type: 'fill-extrusion',
        minzoom: 13.5,
        paint: {
          'fill-extrusion-color': '#dcdad6',
          'fill-extrusion-height': [
            'interpolate',
            ['linear'],
            ['zoom'],
            13.5,
            0,
            14.2,
            ['coalesce', ['get', 'render_height'], 14]
          ],
          'fill-extrusion-base': ['coalesce', ['get', 'render_min_height'], 0],
          'fill-extrusion-opacity': 0.75
        }
      },
      firstSymbolId
    );
  } catch {
    // Gracefully skip 3D extrusions if style schema differs or offline
  }
}

export const DEFAULT_MAP_CENTER: [number, number] = [107.6185, -6.72]; // Java corridor overview (Jakarta–Bandung–Semarang)
export const DEFAULT_MAP_ZOOM = 7.4;
export const DEFAULT_3D_PITCH = 42;
export const DEFAULT_3D_BEARING = -10;
