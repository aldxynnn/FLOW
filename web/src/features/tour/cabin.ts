import * as T from 'three';
import { block, finish, lit, mark, part, pipe, print, weld } from './fabrication';
import { glazing } from './glazing';

function upholstery() {
  const fabric = print(256, 512, (c) => {
    c.fillStyle = '#45494e';
    c.fillRect(0, 0, 256, 512);
    for (let row = 0; row < 128; row++) {
      for (let col = 0; col < 64; col++) {
        c.fillStyle = (col + row) % 2 ? '#22272c' : '#595d61';
        c.fillRect(col * 4, row * 4, 2, 3);
      }
    }
    for (let j = 1; j < 9; j++) {
      c.fillStyle = '#191c2199';
      c.fillRect(0, j * 56, 256, 4);
      c.fillStyle = '#b2b7bb55';
      c.fillRect(0, j * 56 + 4, 256, 2);
    }
  });
  fabric.metalness = 0;
  fabric.roughness = 0.92;
  fabric.bumpMap = fabric.map;
  fabric.bumpScale = 0.002;
  return fabric;
}

// Driver's right is negative X. The truck travels toward negative Z.
export function cabin(body: T.Group) {
  const leather = finish(0x262a30, 0.04, 0.62);
  const seal = finish(0x0a0c10, 0.04, 0.79);
  const trim = finish(0x717780, 0.61, 0.32);
  const orange = finish(0xff6325, 0.06, 0.7);
  const fabric = upholstery();
  const night = glazing(body, seal);
  const inside = new T.Group();
  const box = block.bind(null, inside);
  const rail = pipe.bind(null, inside);
  const insignia = print(128, 128, (c) => {
    c.fillStyle = '#dad6ca';
    mark(c, 6, 6, 116);
  });
  insignia.alphaTest = 0.4;

  // Rear bulkhead, headliner, privacy curtains and overhead storage.
  box(seal, 0, 2.62, -4.31, 2.31, 1.1, 0.19);
  box(leather, 0, 2.36, -4.44, 1.68, 0.35, 0.11, 0.04);
  for (let i = -6; i <= 6; i++) {
    box(leather, 0.114 * i, 2.75, -4.43, 0.107, 0.369, 0.088, 0.032);
  }
  box(leather, 0, 3.1, -5.19, 2.24, 0.1, 1.94);
  box(leather, 0, 3.027, -5.94, 2.204, 0.166, 0.43, 0.034);
  box(seal, 0, 2.954, -5.96, 0.52, 0.1, 0.35, 0.024);
  box(trim, 0, 2.908, -6.027, 0.32, 0.013, 0.12, 0.005);
  const warm = lit(0xffdaab);
  for (const s of [-1, 1]) {
    const x = 0.608 * s;
    box(leather, s * 1.07, 2.555, -4.65, 0.14, 1.03, 0.69);
    for (let i = 0; i < 9; i++)
      box(
        i % 2 ? leather : seal,
        s * (0.75 + i * 0.043),
        2.59,
        -4.81 - 0.027 * Math.cos(i * 2),
        0.057,
        0.97,
        0.155,
        0.025
      );
    box(seal, s * 1.084, 2.58, -4.979, 0.143, 1.04, 0.089, 0.026);
    rail(
      trim,
      0.018,
      [s * 1.053, 2.209, -5.003],
      [s * 1.007, 2.3, -5.06],
      [s * 1.003, 2.64, -5.06],
      [s * 1.053, 2.713, -5.003]
    );
    box(seal, x, 2.932, -6.101, 0.74, 0.093, 0.063, 0.021);
    box(leather, x, 2.936, -6.134, 0.709, 0.069, 0.018, 0.008);
    box(warm, x, 2.925, -6.15, 0.207, 0.009, 0.011);
    // Bolstered high-back seats with separate suspension bases and adjustable headrests.
    box(leather, x, 2.139, -5.26, 0.54, 0.102, 0.49, 0.047);
    box(leather, x, 2.382, -5.055, 0.534, 0.563, 0.184, 0.078).rotation.x = 0.115;
    box(fabric, x, 2.384, -5.155, 0.352, 0.47, 0.083, 0.039).rotation.x = 0.115;
    for (const flank of [-1, 1]) {
      box(leather, x + flank * 0.206, 2.384, -5.138, 0.106, 0.527, 0.172, 0.049).rotation.x = 0.115;
      rail(
        orange,
        0.004,
        [x + flank * 0.164, 2.157, -5.24],
        [x + flank * 0.164, 2.45, -5.207],
        [x + flank * 0.164, 2.597, -5.18]
      );
      box(trim, x + flank * 0.093, 2.674, -5.02, 0.021, 0.12, 0.021, 0.006);
    }
    box(leather, x, 2.781, -5.044, 0.37, 0.206, 0.182, 0.067);
    box(fabric, x, 2.78, -5.126, 0.263, 0.151, 0.029, 0.014);
    part(inside, new T.PlaneGeometry(0.067, 0.067), insignia, x, 2.785, -5.144).rotation.y =
      Math.PI;
    box(orange, s * 0.949, 2.451, -5.106, 0.047, 0.649, 0.019, 0.005).rotation.z = s * -0.074;
    box(seal, s * 0.971, 2.782, -5.11, 0.094, 0.083, 0.048, 0.012);
    box(leather, s * 0.319, 2.268, -5.265, 0.082, 0.087, 0.365, 0.029);
  }

  // Instrument binnacle, padded dash, air outlets and phone cradle.
  box(leather, 0, 2.154, -6.147, 2.172, 0.131, 0.642, 0.047);
  box(seal, 0, 2.221, -6.24, 1.966, 0.018, 0.12, 0.008);
  for (let i = 0; i < 34; i++) box(trim, -0.94 + i * 0.057, 2.231, -6.24, 0.005, 0.003, 0.093);
  box(seal, -0.608, 2.235, -5.979, 0.576, 0.18, 0.334, 0.077);
  box(leather, -0.608, 2.283, -5.974, 0.538, 0.105, 0.329, 0.049);
  box(seal, 0.012, 2.241, -6.015, 0.094, 0.176, 0.084, 0.012);
  box(leather, 0.012, 2.357, -5.994, 0.153, 0.261, 0.044, 0.02).rotation.x = -0.18;
  box(seal, 0.012, 2.355, -6.017, 0.139, 0.232, 0.022, 0.01).rotation.x = -0.18;
  box(trim, -0.025, 2.433, -6.043, 0.042, 0.041, 0.009, 0.004);
  for (const x of [-0.035, -0.016])
    part(
      inside,
      new T.CylinderGeometry(0.008, 0.008, 0.005, 14),
      seal,
      x,
      2.433,
      -6.049
    ).rotation.x = Math.PI / 2;
  part(inside, new T.PlaneGeometry(0.038, 0.038), insignia, 0.012, 2.354, -6.032).rotation.y =
    Math.PI;
  box(orange, 0.012, 2.286, -6.022, 0.16, 0.024, 0.017, 0.007);

  const wheel = new T.Group();
  part(wheel, new T.TorusGeometry(0.236, 0.021, 12, 64), leather);
  part(wheel, new T.TorusGeometry(0.214, 0.004, 6, 64), trim);
  block(wheel, seal, 0, 0, 0, 0.245, 0.151, 0.102, 0.046);
  block(wheel, trim, 0, -0.144, 0, 0.055, 0.171, 0.025, 0.009);
  block(wheel, leather, 0, -0.134, 0.012, 0.042, 0.163, 0.026, 0.008);
  for (const s of [-1, 1]) {
    block(wheel, leather, s * 0.169, 0.01, 0, 0.126, 0.066, 0.042, 0.016).rotation.z = s * 0.15;
    block(wheel, trim, s * 0.164, -0.016, -0.022, 0.108, 0.008, 0.01).rotation.z = s * 0.15;
  }
  part(wheel, new T.TorusGeometry(0.236, 0.022, 12, 8, 0.115), orange).rotation.z =
    Math.PI / 2 - 0.0575;
  wheel.position.set(-0.608, 2.348, -5.65);
  wheel.rotation.x = -0.64;
  inside.add(weld(wheel));
  rail(seal, 0.049, [-0.608, 2.141, -5.84], [-0.608, 2.346, -5.65]);
  for (const s of [-1, 1])
    rail(seal, 0.014, [-0.608, 2.284, -5.74], [-0.608 + s * 0.24, 2.316, -5.71]);
  body.add(weld(inside));

  // Warm practical light inside the cabin; the roof shields the direct sun.
  const light = new T.PointLight(0xffe2b9, 0.58, 1.85, 2);
  light.position.set(0, 2.864, -5.81);
  body.add(light);
  return (dark: number) => {
    night.value = dark;
    light.intensity = 0.58 + 0.94 * dark;
  };
}
