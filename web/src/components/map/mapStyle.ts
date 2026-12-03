import type { StyleSpecification } from 'maplibre-gl';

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

export const DEFAULT_MAP_CENTER: [number, number] = [106.8272, -6.1754]; // Jakarta fallback
export const DEFAULT_MAP_ZOOM = 11;
