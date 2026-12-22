import type maplibregl from 'maplibre-gl';
import type { StyleSpecification } from 'maplibre-gl';

/**
 * Clean OpenFreeMap vector style with warm ceramic tinting & optional 3D extruded buildings (no API key required).
 */
export const FLOW_VECTOR_STYLE_URL = 'https://tiles.openfreemap.org/styles/positron';
export const FLOW_3D_BUILDINGS_LAYER_ID = 'flow-architectural-3d-buildings';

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
 * Applies warm ceramic tinting and optional 3D architectural building extrusions on desktop WebGL maps.
 */
export function applyCeramicMapStyle(
  map: maplibregl.Map,
  enable3DBuildings = true
): void {
  try {
    const style = map.getStyle();
    if (!style || !style.sources || !style.sources.openmaptiles) return;

    if (map.getLayer('background')) {
      map.setPaintProperty('background', 'background-color', '#f6f2ec');
    }

    if (typeof map.setLight === 'function') {
      map.setLight({
        anchor: 'viewport',
        color: '#fffdfb',
        intensity: 0.35,
        position: [1.3, 210, 35]
      });
    }

    const firstSymbolLayerId = (style.layers ?? []).find(
      (layer) => layer.type === 'symbol' && 'layout' in layer && layer.layout?.['text-field']
    )?.id;

    if (!map.getLayer(FLOW_3D_BUILDINGS_LAYER_ID)) {
      map.addLayer(
        {
          id: FLOW_3D_BUILDINGS_LAYER_ID,
          source: 'openmaptiles',
          'source-layer': 'building',
          type: 'fill-extrusion',
          minzoom: 13,
          layout: {
            visibility: enable3DBuildings ? 'visible' : 'none'
          },
          paint: {
            'fill-extrusion-color': [
              'interpolate',
              ['linear'],
              ['coalesce', ['get', 'render_height'], ['get', 'height'], 8],
              0,
              '#f0e9e0',
              24,
              '#e7dfd5',
              60,
              '#a69c92'
            ],
            'fill-extrusion-height': [
              'interpolate',
              ['linear'],
              ['zoom'],
              13,
              0,
              13.6,
              ['coalesce', ['get', 'render_height'], ['get', 'height'], 10]
            ],
            'fill-extrusion-base': [
              'coalesce',
              ['get', 'render_min_height'],
              ['get', 'min_height'],
              0
            ],
            'fill-extrusion-opacity': 0.86
          }
        },
        firstSymbolLayerId
      );
    } else {
      map.setLayoutProperty(
        FLOW_3D_BUILDINGS_LAYER_ID,
        'visibility',
        enable3DBuildings ? 'visible' : 'none'
      );
    }
  } catch {
    // Gracefully skip tinting/3D extrusions if style schema differs or raster fallback is active
  }
}

export function set3DBuildingsVisibility(map: maplibregl.Map, enabled: boolean): void {
  try {
    if (map.getLayer(FLOW_3D_BUILDINGS_LAYER_ID)) {
      map.setLayoutProperty(
        FLOW_3D_BUILDINGS_LAYER_ID,
        'visibility',
        enabled ? 'visible' : 'none'
      );
    }
  } catch {
    // Ignore when raster fallback is active
  }
}

export const DEFAULT_MAP_CENTER: [number, number] = [106.8768, -6.225]; // Greater Jakarta – Cikarang corridor
export const DEFAULT_MAP_ZOOM = 12;
export const DEFAULT_3D_PITCH = 48;
export const DEFAULT_3D_BEARING = -16;
