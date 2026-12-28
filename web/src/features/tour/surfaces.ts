import * as T from 'three';

// Height and roughness share one packed, repeatable tile. The two channels
// are linear data, not colour. Filtered mip levels avoid sparkle at distance.
export function finishDetail(
  material: T.MeshStandardMaterial,
  kind: 'paint' | 'brushed' | 'rubber'
) {
  const size = 256;
  const data = new Uint8Array(size * size * 4);
  let seed = 9204;
  function noise() {
    seed = (seed * 16807) % 2147483647;
    return seed / 2147483647;
  }
  for (let y = 0; y < size; y++) {
    const striation = noise();
    for (let x = 0; x < size; x++) {
      const k = (y * size + x) * 4;
      const grit = noise();
      const wave = Math.sin((2 * Math.PI * x) / 32) * Math.sin((y * Math.PI) / 8);
      const grain = kind === 'brushed' ? 0.88 * striation + 0.12 * grit : grit;
      data[k] = 36 + 184 * grain + 25 * wave;
      data[k + 1] = 255 * (kind === 'rubber' ? 0.83 + 0.17 * grain : 0.54 + 0.46 * grain);
      data[k + 2] = 0;
      data[k + 3] = 255;
    }
  }
  const texture = new T.DataTexture(data, size, size);
  texture.wrapS = texture.wrapT = T.RepeatWrapping;
  texture.minFilter = T.LinearMipMapLinearFilter;
  texture.magFilter = T.LinearFilter;
  texture.generateMipmaps = true;
  texture.needsUpdate = true;
  material.bumpMap = texture;
  material.roughnessMap = texture;
  material.bumpScale = kind === 'rubber' ? 0.012 : kind === 'paint' ? 0.0011 : 0.004;
  return material;
}

// Use metre coordinates on the pressed panels. The lathed tyres keep
// their continuous radial UVs, including the rings around the sidewalls.
export function projectFinish(g: T.BufferGeometry) {
  const p = g.getAttribute('position'),
    n = g.getAttribute('normal');
  const coords = new Float32Array(p.count * 2);
  for (let i = 0; i < p.count; i++) {
    const x = Math.abs(n.getX(i)),
      y = Math.abs(n.getY(i)),
      z = Math.abs(n.getZ(i));
    coords[2 * i] = 1.75 * (x > z ? p.getZ(i) : p.getX(i));
    coords[2 * i + 1] = 1.75 * (y > x && y > z ? p.getZ(i) : p.getY(i));
  }
  g.setAttribute('uv', new T.BufferAttribute(coords, 2));
}
