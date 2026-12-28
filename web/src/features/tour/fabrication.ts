import * as T from 'three';
import { projectFinish } from './surfaces';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js';

export const finish = (color: number, metalness = 0.28, roughness = 0.4) =>
  new T.MeshStandardMaterial({ color, metalness, roughness });
export const lit = (color: number) => new T.MeshBasicMaterial({ color });

export function part(
  parent: T.Group,
  geometry: T.BufferGeometry,
  material: T.Material,
  x = 0,
  y = 0,
  z = 0
) {
  const m = new T.Mesh(geometry, material);
  m.position.set(x, y, z);
  parent.add(m);
  return m;
}
export function block(
  parent: T.Group,
  mat: T.Material,
  x: number,
  y: number,
  z: number,
  w: number,
  h: number,
  d: number,
  r = 0
) {
  return part(
    parent,
    r ? new RoundedBoxGeometry(w, h, d, r >= 0.045 ? 3 : 1, r) : new T.BoxGeometry(w, h, d),
    mat,
    x,
    y,
    z
  );
}
type Point = [number, number, number];
export function pipe(parent: T.Group, mat: T.Material, r: number, ...points: Point[]) {
  const curve = new T.CatmullRomCurve3(
    points.map((p) => new T.Vector3(...p)),
    false,
    'catmullrom',
    0.22
  );
  return part(parent, new T.TubeGeometry(curve, (points.length - 1) * 4, r, 7, false), mat);
}

// Continuous horizontal sections of the cab, with independent front and rear radii.
type Section = [height: number, halfWidth: number, nose: number, back: number, radius: number];
export function shell(parent: T.Group, mat: T.Material, ...sections: Section[]) {
  const xyz: number[] = [],
    indices: number[] = [];
  const n = 8,
    stride = (n + 1) * 4;
  for (const [y, w, near, far, r] of sections) {
    for (let c = 0; c < 4; c++) {
      const radius = c < 2 ? r : Math.min(0.075, r);
      const cx = (c === 0 || c === 3 ? -1 : 1) * (w - radius);
      const cz = c < 2 ? near + radius : far - radius;
      for (let i = 0; i <= n; i++) {
        const a = Math.PI + (c + i / n) * Math.PI * 0.5;
        xyz.push(cx + radius * Math.cos(a), y, cz + radius * Math.sin(a));
      }
    }
  }
  for (let row = 0; row < sections.length - 1; row++) {
    for (let col = 0; col < stride; col++) {
      const a = row * stride + col,
        b = row * stride + ((col + 1) % stride);
      indices.push(a, a + stride, b, b, a + stride, b + stride);
    }
  }
  const surface = new T.BufferGeometry();
  surface.setAttribute('position', new T.Float32BufferAttribute(xyz, 3));
  surface.setIndex(indices);
  surface.computeVertexNormals();
  part(parent, surface, mat);
  for (const top of [false, true]) {
    const start = top ? xyz.length - stride * 3 : 0;
    const cap = new T.BufferGeometry();
    cap.setAttribute(
      'position',
      new T.Float32BufferAttribute(xyz.slice(start, start + stride * 3), 3)
    );
    const faces: number[] = [];
    for (let i = 1; i < stride - 1; i++) faces.push(0, top ? i + 1 : i, top ? i : i + 1);
    cap.setIndex(faces);
    cap.computeVertexNormals();
    part(parent, cap, mat);
  }
}

// Merge rigid assemblies once. Keep independent hinges and axles as child groups.
export function weld(group: T.Group) {
  const byMaterial = new Map<T.Material, T.BufferGeometry[]>();
  for (const mesh of [...group.children]) {
    if (!(mesh instanceof T.Mesh)) continue;
    mesh.updateMatrix();
    const source: T.BufferGeometry = mesh.geometry;
    const g = source.index ? source.toNonIndexed() : source;
    g.applyMatrix4(mesh.matrix);
    if (mesh.material.roughnessMap && !mesh.material.map) {
      if (source.type !== 'LatheGeometry') projectFinish(g);
    } else if (!mesh.material.map) g.deleteAttribute('uv');
    const list = byMaterial.get(mesh.material) ?? [];
    list.push(g);
    byMaterial.set(mesh.material, list);
    group.remove(mesh);
  }
  for (const [mat, list] of byMaterial) {
    const geometry = mergeGeometries(list);
    const m = part(group, geometry, mat);
    m.castShadow = true;
    m.receiveShadow = true;
    list.forEach((g) => g.dispose());
  }
  return group;
}

export function print(w: number, h: number, draw: (c: CanvasRenderingContext2D) => void) {
  const canvas = document.createElement('canvas');
  canvas.width = w;
  canvas.height = h;
  const c = canvas.getContext('2d')!;
  draw(c);
  const map = new T.CanvasTexture(canvas);
  map.colorSpace = T.SRGBColorSpace;
  map.anisotropy = 8;
  return new T.MeshStandardMaterial({ map, roughness: 0.52, metalness: 0.12 });
}
export function barcode(c: CanvasRenderingContext2D, x: number, y: number, w: number, h: number) {
  for (let i = 0; i < 94; i += 2) {
    c.fillRect(x + (i * w) / 94, y, ((i % 7 === 0 ? 1.68 : i % 3 === 0 ? 1.08 : 0.6) * w) / 94, h);
  }
}
export const stamp = new Path2D(
  'M20 1 38 10 20 19 2 10Z M2 13 12 18 12 25 18.5 28.25 18.5 39 2 30.5Z M21.5 21.25 38 13 38 20 28 25 28 27.5 35.5 23.75 35.5 30.5 21.5 37.5Z'
);
export function mark(c: CanvasRenderingContext2D, x: number, y: number, size: number) {
  c.save();
  c.translate(x, y);
  c.scale(size / 40, size / 40);
  c.fill(stamp);
  c.restore();
}
