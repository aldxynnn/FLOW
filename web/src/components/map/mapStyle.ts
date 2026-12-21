import type maplibregl from 'maplibre-gl';
import type { StyleSpecification } from 'maplibre-gl';

/**
 * Commercial OpenMapTiles vector style tuned into FLOW v3.0 "Cargo Diorama" warm ceramic styling
 * with 3D building extrusions (no API key required).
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
 * Applies warm ceramic tinting to base vector layers and mounts matte ceramic 3D extruded buildings
 * so the MapLibre canvas matches the Cargo Diorama scale-model aesthetic.
 */
export function ensure3DBuildingsLayer(map: maplibregl.Map): void {
  try {
    const style = map.getStyle();
    if (!style || !style.sources || !style.sources.openmaptiles) return;

    // Warm ceramic base tinting on Positron background / water layers when present
    if (map.getLayer('background')) {
      map.setPaintProperty('background', 'background-color', '#f7f3ee');
    }
    if (map.getLayer('water')) {
      map.setPaintProperty('water', 'fill-color', '#e8faf2');
    }

    if (map.getLayer('flow-3d-buildings')) return;

    const firstSymbolId = style.layers?.find(
      (layer) =>
        layer.type === 'symbol' &&
        'layout' in layer &&
        layer.layout &&
        'text-field' in layer.layout
    )?.id;

    map.addLayer(
      {
        id: 'flow-3d-buildings',
        source: 'openmaptiles',
        'source-layer': 'building',
        type: 'fill-extrusion',
        minzoom: 12.5,
        paint: {
          'fill-extrusion-color': [
            'interpolate',
            ['linear'],
            ['coalesce', ['get', 'render_height'], 14],
            0,
            '#f1eae2',
            40,
            '#e9e1d8',
            90,
            '#ffe3d0'
          ],
          'fill-extrusion-height': [
            'interpolate',
            ['linear'],
            ['zoom'],
            12.5,
            0,
            13.6,
            ['coalesce', ['get', 'render_height'], 16]
          ],
          'fill-extrusion-base': ['coalesce', ['get', 'render_min_height'], 0],
          'fill-extrusion-opacity': 0.86
        }
      },
      firstSymbolId
    );
  } catch {
    // Gracefully skip 3D extrusions if style schema differs or offline
  }
}

export const DEFAULT_MAP_CENTER: [number, number] = [106.8768, -6.225]; // Greater Jakarta – Cikarang freight corridor
export const DEFAULT_MAP_ZOOM = 12.2;
export const DEFAULT_3D_PITCH = 48;
export const DEFAULT_3D_BEARING = -14;
