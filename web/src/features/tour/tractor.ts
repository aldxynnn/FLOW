import * as T from 'three';
import { cabin } from './cabin';
import { finishDetail } from './surfaces';
import { block, finish, lit, mark, part, pipe, print, shell, weld } from './fabrication';

function wheel() {
  const w = new T.Group();
  const tyre = finishDetail(finish(0x252529, 0.02, 0.94), 'rubber');
  const rim = finish(0xb0b4bc, 0.9, 0.29);
  const dark = finish(0x0e0f10, 0.25, 0.54);
  const satin = finish(0x74777b, 0.8, 0.36);
  // Revolve tyre cross-sections around the axle. Distances are in metres.
  function lathe(mat: T.Material, ...profile: [number, number][]) {
    const g = new T.LatheGeometry(
      profile.map(([a, r]) => new T.Vector2(r, a)),
      48
    );
    part(w, g, mat).rotation.z = -Math.PI / 2;
  }
  lathe(
    tyre,
    [-0.16, 0.31],
    [-0.18, 0.41],
    [-0.172, 0.49],
    [-0.15, 0.516],
    [-0.138, 0.528],
    [-0.1, 0.528],
    [-0.095, 0.506],
    [-0.084, 0.506],
    [-0.08, 0.528],
    [-0.044, 0.528],
    [-0.04, 0.506],
    [-0.031, 0.506],
    [-0.027, 0.528],
    [0.027, 0.528],
    [0.031, 0.506],
    [0.04, 0.506],
    [0.044, 0.528],
    [0.08, 0.528],
    [0.084, 0.506],
    [0.095, 0.506],
    [0.1, 0.528],
    [0.138, 0.528],
    [0.15, 0.516],
    [0.172, 0.49],
    [0.18, 0.44],
    [0.178, 0.372],
    [0.168, 0.31]
  );
  lathe(tyre, [0.174, 0.485], [0.18, 0.482], [0.179, 0.472], [0.175, 0.47]);
  lathe(tyre, [0.178, 0.38], [0.183, 0.376], [0.183, 0.369], [0.178, 0.365]);
  lathe(
    rim,
    [-0.16, 0.33],
    [0.162, 0.33],
    [0.187, 0.342],
    [0.19, 0.326],
    [0.18, 0.31],
    [0.128, 0.299],
    [0.116, 0.25],
    [0.141, 0.205],
    [0.171, 0.185],
    [0.18, 0.09],
    [0.18, 0]
  );
  lathe(satin, [0.173, 0.125], [0.21, 0.12], [0.216, 0.1], [0.217, 0]);
  lathe(rim, [0.213, 0.102], [0.222, 0.098], [0.222, 0]);
  for (let i = 0; i < 10; i++) {
    const a = (i * Math.PI) / 5;
    for (const [r, size, pos, mat] of [
      [0.251, 0.041, 0.128, dark],
      [0.158, 0.021, 0.181, dark],
      [0.158, 0.015, 0.196, rim]
    ] as const) {
      part(
        w,
        new T.CylinderGeometry(size, size, 0.025, r > 0.2 ? 14 : 6),
        mat,
        pos,
        r * Math.sin(a),
        r * Math.cos(a)
      ).rotation.z = Math.PI / 2;
    }
  }
  // Moulded shoulder blocks and the raised sidewall's load-rating marks.
  for (let j = 0; j < 64; j++) {
    const a = (j * Math.PI) / 32;
    for (const s of [-1, 1]) {
      block(
        w,
        tyre,
        s * 0.116,
        0.525 * Math.cos(a),
        0.525 * Math.sin(a),
        0.054,
        0.012,
        0.038
      ).rotation.x = a;
    }
    if (j % 16 < 7)
      block(
        w,
        tyre,
        0.18,
        0.435 * Math.cos(a),
        0.435 * Math.sin(a),
        0.007,
        0.025,
        0.009
      ).rotation.x = a;
  }
  return weld(w);
}

export function tractor(body: T.Group) {
  const pearl = new T.MeshPhysicalMaterial({
      color: 0x525c69,
      metalness: 0.56,
      roughness: 0.34,
      clearcoat: 0.64,
      clearcoatRoughness: 0.135
    }),
    black = finish(0x101114, 0.1, 0.55),
    trim = finish(0x313337, 0.44, 0.37);
  const alloy = finish(0xafb3b7, 0.85, 0.29),
    chrome = finish(0xd8e0e6, 0.92, 0.14);
  const glaze = finish(0x101c28, 0.48, 0.075);
  const lightCab = cabin(body);
  finishDetail(pearl, 'paint');
  finishDetail(alloy, 'brushed');
  const orange = finish(0xfb4b07, 0.15, 0.32);
  const lamp = lit(0xf5fcff),
    amber = lit(0xff8715);
  const sides = [-1, 1];
  const box = block.bind(null, body),
    rod = pipe.bind(null, body),
    panel = shell.bind(null, body);

  // Frame rails, tank, landing gear, air suspension and side-impact guards.
  box(black, 0, 0.87, 0, 1.15, 0.35, 12.6, 0.035);
  box(trim, 0, 1.11, 1.34, 2.48, 0.145, 10.43, 0.021);
  box(black, 0, 1, -2.49, 1.96, 0.09, 1.9);
  box(trim, 0, 0.67, -0.72, 1.98, 0.63, 1.87, 0.1);
  const tyre = wheel(),
    wheels: T.Group[] = [];
  for (const z of [-5.24, -2.69, 3.27, 4.49, 5.71]) {
    box(black, 0, 0.52, z, 2, 0.2, 0.24);
    for (const s of sides) {
      const tire = tyre.clone();
      tire.position.set(1.04 * s, 0.529, z);
      tire.rotation.y = s < 0 ? Math.PI : 0;
      body.add(tire);
      wheels.push(tire);
      if (z > -4) box(black, s * 0.847, 0.524, z, 0.34, 0.88, 0.82, 0.12);
      if (z > -4) box(black, 1.018 * s, 0.57, z + 0.565, 0.4, 0.706, 0.036);
      if (z < -4) continue;
      for (let i = -3; i <= 3; i++) {
        const a = i * 0.3;
        box(
          trim,
          s * 1.055,
          0.529 + 0.571 * Math.cos(a),
          z + 0.571 * Math.sin(a),
          0.421,
          0.05,
          0.185,
          0.014
        ).rotation.x = a;
      }
    }
  }
  for (const s of sides) {
    box(alloy, 1.011 * s, 0.668, -0.72, 0.32, 0.68, 1.79, 0.15);
    for (const y of [0.47, 0.82]) box(trim, s * 1.171, y, -0.72, 0.008, 0.012, 1.53);
    box(black, 1.062 * s, 1.008, -1.07, 0.132, 0.052, 0.15, 0.024);
    for (const z of [-1.36, -0.13]) box(trim, 1.022 * s, 0.668, z, 0.332, 0.698, 0.063, 0.06);
    for (const z of [0.42, 2.43]) {
      box(black, 0.94 * s, 0.75, z, 0.16, 0.74, 0.15, 0.01);
      box(trim, 0.94 * s, 0.369, z, 0.245, 0.055, 0.255);
    }
    for (const y of [0.47, 0.78]) box(alloy, s * 1.167, y, 1.36, 0.072, 0.12, 2.4, 0.012);
    for (let i = 0; i < 10; i++) {
      box(black, s * 1.24, 1.104, -3.48 + i * 1.07, 0.044, 0.061, 0.16);
      box(amber, s * 1.266, 1.104, -3.48 + i * 1.07, 0.01, 0.04, 0.113);
    }
  }
  // Cab-over body with separate floating bumper, fenders, windscreen, visor and roof fairing.
  panel(black, [0.195, 1.134, -6.56, -5.85, 0.21], [0.264, 1.205, -6.658, -5.85, 0.254]);
  panel(
    pearl,
    [0.268, 1.19, -6.646, -5.844, 0.22],
    [0.345, 1.235, -6.686, -5.844, 0.217],
    [0.802, 1.24, -6.675, -5.844, 0.21],
    [0.913, 1.21, -6.634, -5.844, 0.19]
  );
  panel(trim, [0.913, 1.21, -6.63, -5.85, 0.19], [1.264, 1.207, -6.6, -5.85, 0.21]);
  panel(
    pearl,
    [1.044, 1.182, -6.593, -4.126, 0.218],
    [1.143, 1.218, -6.638, -4.118, 0.235],
    [1.89, 1.212, -6.63, -4.114, 0.246],
    [2.055, 1.19, -6.596, -4.114, 0.24]
  );
  panel(black, [2.055, 1.188, -6.597, -4.117, 0.24], [2.133, 1.185, -6.58, -4.12, 0.242]);
  panel(
    pearl,
    [3.144, 1.152, -6.367, -4.1, 0.276],
    [3.296, 1.152, -6.335, -4.1, 0.265],
    [3.45, 1.142, -6.284, -4.1, 0.276],
    [3.548, 1.106, -6.146, -4.1, 0.286],
    [3.578, 1.06, -6.055, -4.1, 0.297]
  );
  panel(
    pearl,
    [3.53, 1.096, -6.007, -4.01, 0.3],
    [3.607, 1.103, -5.861, -4.01, 0.311],
    [3.84, 1.154, -5.307, -4.01, 0.28],
    [3.995, 1.198, -4.725, -4.01, 0.2],
    [4.014, 1.176, -4.54, -4.01, 0.155]
  );
  panel(
    black,
    [2.981, 1.121, -6.563, -6.246, 0.13],
    [3.113, 1.147, -6.535, -6.246, 0.145],
    [3.155, 1.147, -6.465, -6.246, 0.15]
  );
  box(trim, 0, 3.59, -5.66, 1.04, 0.032, 0.54, 0.012);
  for (const x of [-0.86, -0.69, 0.69, 0.86]) {
    rod(trim, 0.013, [x, 3.65, -5.734], [x, 3.854, -5.31], [x, 4.017, -4.695], [x, 4.023, -4.163]);
  }
  for (let i = 0; i < 6; i++) {
    box(trim, 0, 3.194 + 0.024 * i, -6.372 + i * 0.005, 0.87 - i * 0.036, 0.018, 0.026, 0.007);
  }
  box(black, 0, 0.278, -6.663, 1.486, 0.082, 0.099, 0.029);
  box(alloy, 0, 0.314, -6.701, 1.397, 0.018, 0.053);

  // Flush marker lights, a lower intake lip and a graphite wind deflector.
  for (const x of [-0.54, -0.27, 0, 0.27, 0.54]) {
    box(black, x, 3.48, -6.253, 0.143, 0.044, 0.044, 0.015);
    box(amber, x, 3.48, -6.278, 0.1, 0.019, 0.009);
  }
  box(trim, 0, 3.11, -6.535, 2.01, 0.028, 0.023, 0.009);
  box(black, 0, 1.662, -6.645, 1.84, 0.071, 0.06, 0.02);
  box(orange, 0, 1.665, -6.679, 1.84, 0.018, 0.008);
  // Black perforated radiator with a recessed mesh and chrome highlight on each blade.
  const mesh = print(512, 256, (c) => {
    c.fillStyle = '#111316';
    c.fillRect(0, 0, 512, 256);
    c.fillStyle = '#72757a';
    for (let i = 0; i < 512; i += 9)
      for (let j = 0; j < 256; j += 7) c.fillRect(i + (j % 2) * 4, j, 6, 1.5);
  });
  function front(mat: T.Material, y: number, z: number, w: number, h: number) {
    part(body, new T.PlaneGeometry(w, h), mat, 0, y, z).rotation.y = Math.PI;
  }
  for (const [y, h, z, w] of [
    [0.597, 0.618, -6.688, 1.58],
    [1.274, 0.71, -6.64, 1.754]
  ] as const) {
    box(black, 0, y, z, w, h, 0.044, 0.021);
    front(mesh, y, z - 0.025, w - 0.05, h - 0.028);
    for (let i = 0; i < 4; i++) {
      const row = y + (h * (i - 1.5)) / 4;
      const width = w - 0.15 + 0.046 * i;
      box(trim, 0, row, z - 0.039, width, 0.059, 0.046, 0.016);
      box(i === 3 ? chrome : alloy, 0, row + 0.026, z - 0.055, width - 0.008, 0.011, 0.018);
      for (const s of [-1, 1]) {
        box(trim, s * (width / 2 - 0.019), row, z - 0.057, 0.037, 0.064, 0.021, 0.008);
      }
    }
  }
  box(black, 0, 0.907, -6.671, 1.845, 0.05, 0.04, 0.01);
  box(black, 0, 1.799, -6.634, 1.898, 0.2, 0.042, 0.019);
  box(chrome, 0, 1.896, -6.658, 1.88, 0.012, 0.011);
  const type = print(768, 72, (c) => {
    c.fillStyle = '#141619';
    c.fillRect(0, 0, 768, 72);
    c.fillStyle = 'white';
    c.font = 'bold 51px Arial';
    c.textAlign = 'center';
    c.fillText('F  L  O  W', 384, 55);
  });
  front(type, 1.798, -6.658, 1.83, 0.17);
  const plate = print(320, 80, (c) => {
    c.fillStyle = '#ffbd21';
    c.fillRect(0, 0, 320, 80);
    c.fillStyle = '#151413';
    c.font = 'bold 45px Arial';
    c.fillText('B  9204  FLW', 16, 57);
  });
  front(plate, 0.55, -6.779, 0.5, 0.129);
  const decal = print(192, 192, (c) => {
    c.fillStyle = '#ff4c05';
    mark(c, 12, 12, 168);
  });
  decal.alphaTest = 0.35;
  for (const s of sides) {
    // Cab side panels, weather seals, door handle, step treads and wheel arch.
    box(pearl, s * 1.01, 1.985, -4.557, 0.386, 1.845, 0.87, 0.077);
    box(pearl, s * 1.086, 2.633, -4.563, 0.211, 1.208, 0.875, 0.064);
    box(pearl, s * 1.105, 2.44, -4.082, 0.128, 2.038, 0.143, 0.024);
    box(black, s * 1.207, 1.927, -4.699, 0.042, 0.063, 0.204, 0.019);
    box(trim, s * 1.191, 2.593, -5.738, 0.029, 1.015, 0.056, 0.012).rotation.x = 0.14;
    rod(
      black,
      0.011,
      [s * 1.215, 1.189, -4.49],
      [s * 1.221, 1.952, -4.49],
      [s * 1.204, 3.268, -4.49]
    );
    rod(
      pearl,
      0.051,
      [s * 1.155, 2.049, -6.404],
      [s * 1.138, 2.4, -6.345],
      [s * 1.126, 3.164, -6.143]
    );
    box(pearl, s * 1.116, 0.72, -4.268, 0.222, 0.746, 0.65, 0.04);
    box(trim, s * 1.123, 0.57, -4.237, 0.214, 0.412, 0.544, 0.028);
    for (let i = 0; i < 3; i++)
      box(alloy, s * 1.183, 0.391 + i * 0.188, -4.211, 0.135, 0.035, 0.458, 0.009);
    for (let i = -5; i <= 5; i++) {
      const a = i * 0.244;
      box(
        trim,
        s * 1.109,
        0.529 + 0.589 * Math.cos(a),
        -5.24 + 0.589 * Math.sin(a),
        0.293,
        0.073,
        0.158,
        0.009
      ).rotation.x = a;
      box(
        pearl,
        s * 1.187,
        0.529 + 0.64 * Math.cos(a),
        -5.24 + 0.64 * Math.sin(a),
        0.13,
        0.07,
        0.169,
        0.009
      ).rotation.x = a;
    }
    box(orange, s * 1.222, 1.258, -5.28, 0.015, 0.064, 2.238);
    // Painted diagonal fleet stripes on the sleeper panel.
    for (let j = 0; j < 3; j++)
      box(orange, s * 1.211, 2.79, -4.78 + j * 0.139, 0.012, 0.535, 0.071).rotation.x = 0.42;
    box(trim, s * 1.196, 2.611, -4.984, 0.028, 1.027, 0.053);
    box(black, s * 1.212, 2.115, -5.591, 0.024, 0.051, 1.19);
    box(alloy, s * 1.227, 2.101, -5.591, 0.011, 0.012, 1.177);
    box(trim, s * 1.218, 1.329, -5.28, 0.015, 0.025, 2.238);
    rod(trim, 0.018, [s * 1.158, 3.183, -6.088], [s * 1.158, 3.167, -4.374]);
    rod(
      black,
      0.012,
      [s * 1.183, 2.114, -6.17],
      [s * 1.215, 1.997, -6.232],
      [s * 1.227, 1.277, -6.232]
    );
    box(black, s * 1.216, 1.658, -4.239, 0.019, 0.532, 0.259, 0.009);
    for (let j = 0; j < 7; j++) box(trim, s * 1.23, 1.44 + j * 0.07, -4.24, 0.021, 0.025, 0.214);
    box(black, s * 1.217, 0.572, -6.113, 0.025, 0.401, 0.395, 0.008);
    for (let j = 0; j < 3; j++)
      box(alloy, s * 1.228, 0.402 + 0.159 * j, -6.113, 0.024, 0.027, 0.398);
    box(amber, s * 1.252, 0.957, -6.125, 0.032, 0.06, 0.176);
    box(chrome, s * 0.905, 1.803, -6.65, 0.033, 0.163, 0.044);
    box(black, s * 1.19, 2.242, -4.764, 0.031, 0.057, 0.217);
    box(chrome, s * 1.202, 2.248, -4.761, 0.032, 0.016, 0.151);
    box(black, s * 0.94, 1.295, -6.632, 0.137, 0.649, 0.057, 0.023);
    for (let i = 0; i < 6; i++)
      box(trim, s * 0.94, 1.056 + 0.093 * i, -6.668, 0.113, 0.029, 0.039, 0.01);
    rod(
      chrome,
      0.013,
      [s * 0.986, 1.013, -6.635],
      [s * 1.082, 1.134, -6.564],
      [s * 1.134, 1.838, -6.556]
    );
    part(body, new T.PlaneGeometry(0.379, 0.379), decal, s * 1.223, 1.662, -5.363).rotation.y =
      (s * Math.PI) / 2;
    // Mirrors are carried by two tubular brackets. Offset the mirror glass from its shell.
    rod(
      black,
      0.031,
      [s * 1.121, 3.122, -6.18],
      [s * 1.491, 3.083, -6.15],
      [s * 1.509, 2.116, -6.143],
      [s * 1.201, 2.081, -6.188]
    );
    for (const [y, h] of [
      [2.429, 0.473],
      [2.834, 0.272]
    ] as const) {
      box(black, s * 1.425, y, -6.176, 0.293, h, 0.194, 0.068);
      box(pearl, s * 1.425, y, -6.22, 0.274, h - 0.03, 0.144, 0.068);
      box(chrome, s * 1.424, y, -6.076, 0.249, h - 0.048, 0.016, 0.008);
    }
    box(black, 1.006 * s, 0.673, -6.672, 0.397, 0.445, 0.112, 0.049);
    box(chrome, 1.003 * s, 0.682, -6.721, 0.305, 0.306, 0.031, 0.014);
    box(glaze, 1.003 * s, 0.698, -6.742, 0.272, 0.254, 0.018, 0.008);
    for (const offset of [-0.06, 0.06])
      part(
        body,
        new T.CylinderGeometry(0.051, 0.051, 0.036, 24),
        chrome,
        1.01 * s + offset,
        0.707,
        -6.76
      ).rotation.x = Math.PI / 2;
    for (const dx of [-0.06, 0.06]) {
      part(
        body,
        new T.CylinderGeometry(0.035, 0.035, 0.012, 16),
        lamp,
        s * 1.01 + dx,
        0.707,
        -6.78
      ).rotation.x = Math.PI / 2;
    }
    box(lamp, s * 1.009, 0.82, -6.759, 0.321, 0.038, 0.019);
    box(lamp, s * 1.128, 0.703, -6.759, 0.027, 0.241, 0.022);
    box(lamp, s * 1.064, 0.591, -6.759, 0.137, 0.024, 0.019);
    box(amber, s * 1.009, 0.506, -6.744, 0.268, 0.022, 0.024);
    box(black, s * 1.013, 0.376, -6.68, 0.282, 0.073, 0.064, 0.018);
    box(lamp, s * 1.013, 0.381, -6.716, 0.217, 0.026, 0.019);
    box(black, s * 0.877, 3.325, -6.33, 0.298, 0.075, 0.071, 0.031);
    box(lamp, s * 0.877, 3.325, -6.37, 0.21, 0.028, 0.019);
    rod(black, 0.011, [s * 0.983, 3.5, -5.99], [s * 0.98, 3.923, -5.883]);
  }
  // Pivot on the scuttle. Sweep in the plane of the raked glass, with
  // each blade attached to its arm at the centre clip.
  const wipers = [-0.65, 0, 0.65].map((x) => {
    const pivot = new T.Group(),
      arm = new T.Group();
    pivot.position.set(x - 0.194, 2.078, -6.622 + 0.026 * x * x);
    pivot.rotation.x = 0.184;
    body.add(pivot);
    pivot.add(arm);
    block(body, black, x - 0.194, 2.078, -6.597, 0.052, 0.05, 0.067, 0.015);
    pipe(arm, black, 0.011, [0, 0, 0], [0.085, 0.056, -0.006], [0.201, 0.147, 0]);
    block(arm, trim, 0.201, 0.152, 0, 0.059, 0.03, 0.031, 0.006).rotation.z = 0.046;
    for (const s of [-1, 1]) {
      pipe(
        arm,
        black,
        0.006,
        [0.201, 0.15, 0],
        [0.201 + s * 0.084, 0.15 + s * 0.005, 0],
        [0.201 + s * 0.124, 0.159 + s * 0.008, 0.004]
      );
    }
    block(arm, black, 0.201, 0.163, 0.008, 0.591, 0.017, 0.015, 0.006).rotation.z = 0.056;
    return weld(arm);
  });
  weld(body);
  return { wheels, lightCab, wipers };
}
