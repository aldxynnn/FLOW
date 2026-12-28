import * as T from 'three';
import { print } from './fabrication';

// A surveyed loading bay in the same metre-scale coordinates as the axles.
// A single transparent decal keeps the thin markings antialiased at oblique angles.
export function loadingBay() {
  const ink = print(512, 1536, (c) => {
    c.strokeStyle = '#80838d';
    c.lineWidth = 3;
    for (const x of [65, 447]) {
      c.beginPath();
      c.moveTo(x, 145);
      c.lineTo(x, 1391);
      c.stroke();
      for (let i = 0; i <= 14; i++) {
        const y = 138 + i * 90;
        c.fillStyle = '#80838d';
        c.fillRect(x < 256 ? x - 15 : x, y, 15, 3);
      }
      c.fillStyle = '#ff5618';
      for (const y of [94, 1371]) {
        c.fillRect(x - 4, y, 8, 71);
        c.fillRect(x < 256 ? x : x - 66, y < 300 ? y : y + 63, 66, 8);
      }
    }
    c.fillStyle = '#80838d';
    c.font = 'bold 41px monospace';
    c.textAlign = 'center';
    c.translate(256, 110);
    c.rotate(Math.PI);
    c.fillText('04', 0, 0);
  });
  const mat = new T.MeshBasicMaterial({ map: ink.map, transparent: true, depthWrite: false });
  ink.dispose();
  const bay = new T.Mesh(new T.PlaneGeometry(5.6, 16.8), mat);
  bay.rotation.x = -Math.PI / 2;
  bay.position.y = -0.009;
  return bay;
}

// Light on the ground and a much smaller bloom at each lens. The beams turn
// away from the viewer as the camera moves around to the back of the truck.
export function headlamps(body: T.Group) {
  const glow = print(128, 128, (c) => {
    const falloff = c.createRadialGradient(64, 64, 0, 64, 64, 64);
    falloff.addColorStop(0, '#ffffff');
    falloff.addColorStop(0.12, '#cee7ff9a');
    falloff.addColorStop(0.42, '#a3caff2b');
    falloff.addColorStop(1, '#a3caff00');
    c.fillStyle = falloff;
    c.fillRect(0, 0, 128, 128);
  });
  const mat = new T.MeshBasicMaterial({
    map: glow.map,
    transparent: true,
    depthWrite: false,
    blending: T.AdditiveBlending
  });
  glow.dispose();
  const spill = mat.clone();
  const lenses: T.Mesh[] = [];
  for (const x of [-1, 1]) {
    const pool = new T.Mesh(new T.PlaneGeometry(1.7, 2.6), spill);
    pool.rotation.x = -Math.PI / 2;
    pool.position.set(x, 0.012, -7.52);
    const lens = new T.Mesh(new T.PlaneGeometry(1.09, 0.85), mat);
    lens.position.set(x, 0.73, -6.82);
    lenses.push(lens);
    body.add(pool, lens);
  }
  return (camera: T.Camera, dark: number) => {
    const incidence = T.MathUtils.smoothstep(-camera.position.z, 6.8, 12);
    mat.opacity = incidence * (0.32 + dark * 0.68);
    spill.opacity = dark * 0.41;
    for (const lens of lenses) lens.quaternion.copy(camera.quaternion);
  };
}
