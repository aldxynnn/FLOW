import * as T from 'three';
import { barcode, block, finish, lit, mark, part, print, weld } from './fabrication';
import { tractor } from './tractor';

// A single shipment connects the container, waybill and sample tracking page.
function container() {
  const load = new T.Group(),
    doors: T.Group[] = [];
  const paint = finish(0xe7480b, 0.17, 0.48),
    lip = finish(0xc03905, 0.23, 0.45);
  const alloy = finish(0xbec1c3, 0.81, 0.32),
    iron = finish(0x474849, 0.65, 0.37);
  const black = finish(0x141414),
    reflector = lit(0xffc24d),
    red = lit(0xf2290c);
  const white = finish(0xebe8dc, 0.11);
  const sideInk = print(3072, 816, (c) => {
    const color = c.createLinearGradient(0, 0, 0, 816);
    color.addColorStop(0, '#af3002');
    color.addColorStop(0.04, '#ff5f19');
    color.addColorStop(0.85, '#ff4d07');
    color.addColorStop(1, '#b02c05');
    c.fillStyle = color;
    c.fillRect(0, 0, 3072, 816);
    // Angled enamel bands wrap the ends, clear of the serial and waybill marks.
    c.save();
    c.transform(1, 0, -0.44, 1, 0, 0);
    for (const x of [120, 3000]) {
      c.fillStyle = '#90210275';
      c.fillRect(x, 0, 172, 816);
      c.fillStyle = '#ffb57e75';
      c.fillRect(x + 191, 0, 35, 816);
      c.fillRect(x + 246, 0, 14, 816);
    }
    c.restore();
    c.fillStyle = '#fff9eb';
    c.font = 'bold 482px Arial';
    c.textAlign = 'left';
    mark(c, 525, 172, 460);
    c.fillText('FLOW', 1022, 579, 1450);
    c.font = 'bold 39px monospace';
    c.fillText('FLWU  040204  7', 2643, 100);
    c.fillText('45G1', 2643, 156);
    c.font = 'bold 29px monospace';
    c.fillText('FLEET OPERATIONS', 71, 738);
    c.fillText('JKT     /     ID', 2654, 738);
    let seed = 17;
    for (let k = 0; k < 46000; k++) {
      seed = (seed * 16807) % 2147483647;
      c.fillStyle = k % 2 ? '#26090023' : '#fff8e621';
      c.fillRect(seed % 3072, (seed >> 7) % 816, 1.9, k % 14 ? 1.9 : 7);
    }
    // Slightly uneven paint along the rolled edges; run-off under the top rail.
    for (let k = 0; k < 820; k++) {
      seed = (seed * 16807) % 2147483647;
      const x = seed % 3072,
        length = 9 + (seed % 109);
      const streak = c.createLinearGradient(x, 0, x, length);
      streak.addColorStop(0, '#48170342');
      streak.addColorStop(1, '#48170300');
      c.fillStyle = streak;
      c.fillRect(x, 0, 1 + (seed % 4), length);
      c.fillStyle = '#4b250f54';
      c.fillRect(x, 809 - (seed % 19), 1 + (seed % 13), 1 + (seed % 3));
    }
    for (let i = 0; i < 40; i++) {
      const left = i * 76.8;
      const occlusion = c.createLinearGradient(left, 0, left + 76.8, 0);
      occlusion.addColorStop(0, '#3c10001c');
      occlusion.addColorStop(0.27, '#3910001a');
      occlusion.addColorStop(0.47, '#44100000');
      occlusion.addColorStop(0.78, '#ffffff0a');
      occlusion.addColorStop(1, '#3c10001c');
      c.fillStyle = occlusion;
      c.fillRect(left, 0, 77, 816);
    }
  });
  sideInk.roughness = 0.41;
  sideInk.metalness = 0.2;
  const lettering = print(512, 400, (c) => {
    c.fillStyle = '#ed4906';
    c.fillRect(0, 0, 512, 400);
    c.fillStyle = 'white';
    c.font = 'bold 43px monospace';
    c.fillText('FLWU  040204  7', 42, 70);
    c.fillText('45G1', 42, 129);
    c.font = 'bold 30px monospace';
    c.fillText('MAX GROSS  30,480 KG', 42, 220);
    c.fillText('TARE        3,720 KG', 42, 277);
    c.fillText('NET        26,760 KG', 42, 334);
  });
  const deck = block.bind(null, load);
  deck(iron, 0, 1.229, 1.345, 2.5, 0.117, 10.38);
  deck(paint, 0, 4.007, 1.345, 2.508, 0.08, 10.38);
  deck(paint, 0, 2.617, -3.802, 2.44, 2.75, 0.081);
  for (let i = 0; i < 40; i++) {
    deck(paint, 0, 4.055, -3.625 + i * 0.254, 2.218, 0.042, 0.135, 0.019);
  }
  for (const s of [-1, 1]) {
    // Flat pressed steel between folds, with a small radius at each bend.
    const side = new T.PlaneGeometry(10.24, 2.684, 480, 1);
    const profile = [0, 0, 0, 0.002, 0.017, 0.032, 0.034, 0.034, 0.034, 0.032, 0.017, 0.002];
    for (let i = 0; i < side.attributes.position!.count; i++)
      side.attributes.position!.setZ(i, profile[(i % 481) % 12]!);
    side.computeVertexNormals();
    part(load, side, sideInk, s * 1.216, 2.621, 1.345).rotation.y = (s * Math.PI) / 2;
    deck(iron, s * 1.176, 2.63, 1.345, 0.032, 2.7, 10.3);
    for (const z of [-3.782, 6.477]) {
      deck(lip, s * 1.196, 2.62, z, 0.138, 2.85, 0.142, 0.012);
      for (const y of [1.248, 4]) {
        deck(iron, s * 1.201, y, z, 0.156, 0.129, 0.148, 0.016);
        deck(black, s * 1.279, y, z, 0.006, 0.045, 0.078);
      }
    }
    for (const y of [1.254, 3.989]) deck(paint, s * 1.205, y, 1.345, 0.121, 0.113, 10.14, 0.008);
    for (let i = 0; i < 20; i++) {
      deck(i % 2 === 0 ? white : red, s * 1.268, 1.236, -3.514 + i * 0.512, 0.011, 0.034, 0.481);
    }
    const hinge = new T.Group();
    hinge.position.set(s * 1.199, 2.617, 6.566);
    const panel = block.bind(null, hinge);
    panel(lip, -s * 0.597, 0, 0, 1.18, 2.703, 0.081, 0.019);
    for (let i = 0; i < 5; i++)
      panel(paint, -s * 0.595, -1.04 + i * 0.523, 0.04, 1.11, 0.423, 0.062, 0.028);
    for (const x of [0.207, 0.969]) {
      part(hinge, new T.CylinderGeometry(0.027, 0.027, 2.664, 12), alloy, -s * x, 0, 0.127);
      for (const y of [-1.247, -0.61, 0.601, 1.247])
        panel(alloy, -s * x, y, 0.127, 0.088, 0.102, 0.072, 0.01);
      panel(iron, -s * x, -0.451, 0.148, 0.12, 0.099, 0.08);
      panel(alloy, -s * (x + 0.081), -0.446, 0.187, 0.297, 0.033, 0.035, 0.012);
    }
    for (const y of [-1.184, -0.57, 0.59, 1.186])
      panel(alloy, 0, y, 0.081, 0.222, 0.078, 0.079, 0.011);
    if (s > 0) part(hinge, new T.PlaneGeometry(0.675, 0.484), lettering, -0.587, 0.59, 0.084);
    else {
      const logo = print(256, 256, (c) => {
        c.fillStyle = '#ec4906';
        c.fillRect(0, 0, 256, 256);
        c.fillStyle = 'white';
        mark(c, 6, 6, 244);
      });
      part(hinge, new T.PlaneGeometry(0.442, 0.442), logo, 0.589, 0.59, 0.081);
    }
    for (const y of [-1.19, 1.19]) panel(lip, -s * 0.598, y, -0.053, 1.143, 0.123, 0.04, 0.009);
    for (const x of [0.082, 1.113]) panel(lip, -s * x, 0, -0.058, 0.063, 2.536, 0.041, 0.009);
    panel(iron, -s * 0.582, -0.99, -0.053, 0.41, 0.183, 0.013);
    panel(reflector, -s * 0.608, -1.107, 0.086, 0.524, 0.095, 0.008);
    doors.push(weld(hinge));
    load.add(hinge);
  }
  const carton = finish(0x936939, 0.03, 0.94),
    tape = finish(0x805430, 0.05, 0.55);
  const cargo = new T.Group();
  const pack = block.bind(null, cargo);
  // Leave an unloading lane between the first pallet and the rear doors.
  for (let i = 0; i < 4; i++)
    for (const s of [-1, 1]) {
      const x = 0.589 * s,
        z = 4.428 - i * 2.02;
      for (let k = 0; k < 4; k++) pack(tape, x, 1.358, z - 0.719 + k * 0.48, 1.089, 0.137, 0.12);
      pack(carton, x, 1.449, z, 1.09, 0.059, 1.92);
      for (let r = 0; r < 4; r++)
        for (const row of [-1, 1]) {
          const y = 1.769 + r * 0.571,
            zz = z + row * 0.48;
          pack(carton, x, y, zz, 1.048, 0.559, 0.94, 0.016);
          pack(tape, x, y, zz, 0.084, 0.563, 0.95);
          pack(white, x + 0.279, y + 0.06, zz + 0.473, 0.279, 0.161, 0.009);
          pack(black, x + 0.234, y + 0.074, zz + 0.48, 0.139, 0.036, 0.004);
          pack(black, x + 0.25, y + 0.04, zz + 0.48, 0.168, 0.013, 0.004);
        }
    }
  load.add(weld(cargo));
  weld(load);
  return { load, doors, cargo };
}

function crane() {
  const lift = new T.Group(),
    yellow = finish(0xe3a11a, 0.41),
    rail = finish(0x383a3e, 0.68),
    dark = finish(0x171819);
  const b = block.bind(null, lift);
  b(rail, 0, 0.316, 1.345, 1.026, 0.346, 9.91, 0.019);
  for (const s of [-1, 1]) {
    b(yellow, s * 0.515, 0.326, 1.345, 0.145, 0.412, 7.52, 0.013);
    for (const z of [-3.7, 6.39]) {
      b(yellow, s * 0.624, 0.181, z, 1.272, 0.287, 0.283, 0.013);
      b(rail, s * 1.19, 0.049, z, 0.274, 0.114, 0.294);
      b(rail, s * 0.531, 0.63, z, 0.211, 0.629, 0.25);
      const k = z > 1 ? -1 : 1;
      b(yellow, s * 0.534, 0.617, z + k * 0.72, 0.125, 0.173, 1.77, 0.012).rotation.x = k * 0.32;
      for (let i = 0; i < 5; i++)
        b(dark, s * 0.592, 0.326, z + k * (1.481 + i * 0.267), 0.014, 0.409, 0.141).rotation.x =
          0.43;
      const pulley = part(
        lift,
        new T.CylinderGeometry(0.262, 0.262, 0.159, 24),
        dark,
        s * 0.633,
        0.846,
        z
      );
      pulley.rotation.z = Math.PI / 2;
      for (const off of [-0.215, 0.215]) b(rail, s * 0.633, 6.801, z + off, 0.027, 12, 0.027);
    }
  }
  return weld(lift);
}

export function buildTruck() {
  const body = new T.Group(),
    { wheels, lightCab, wipers } = tractor(body);
  const { load, doors, cargo } = container(),
    lift = crane(),
    gate = new T.Group();
  const rear = new T.Group();
  const bumper = finish(0x2d3034),
    red = lit(0xf43419),
    orange = lit(0xffac0d);
  for (const s of [-1, 1]) {
    block(rear, bumper, 0.913 * s, 0.881, 6.52, 0.621, 0.287, 0.162, 0.03);
    for (let i = 0; i < 3; i++)
      block(
        rear,
        i === 2 ? orange : red,
        (0.752 + i * 0.169) * s,
        0.887,
        6.615,
        0.147,
        0.132,
        0.032,
        0.01
      );
    block(rear, bumper, s * 0.819, 0.614, 6.402, 0.103, 0.709, 0.144);
  }
  block(rear, bumper, 0, 0.332, 6.469, 2.41, 0.156, 0.164, 0.02);
  block(rear, red, 0, 0.332, 6.56, 2.293, 0.043, 0.02);
  block(gate, bumper, 0, 0, 0.87, 2.31, 0.098, 1.76, 0.025);
  for (const sign of [-1, 1]) {
    block(gate, orange, sign * 1.096, 0.058, 0.892, 0.062, 0.012, 1.675);
    block(gate, red, sign * 0.91, 0, 1.76, 0.312, 0.063, 0.016);
    block(gate, bumper, sign * 0.9, -0.089, 0.511, 0.095, 0.112, 1.24);
  }
  body.add(weld(rear), load, lift, weld(gate));
  return { body, wheels, doors, load, lift, gate, lightCab, wipers, cargo };
}

export function buildParcel() {
  const parcel = new T.Group();
  const kraft = print(1024, 768, (c) => {
    c.fillStyle = '#aa7946';
    c.fillRect(0, 0, 1024, 768);
    let seed = 5543;
    const rand = () => {
      seed = (seed * 16807) % 2147483647;
      return seed / 2147483647;
    };
    for (let i = 0; i < 82000; i++) {
      c.fillStyle = i % 2 ? '#3a1c0017' : '#ffffff14';
      c.fillRect(rand() * 1024, rand() * 768, rand() * 3, 1.4);
    }
  });
  kraft.roughness = 0.92;
  kraft.metalness = 0;
  const tape = print(128, 1024, (c) => {
    c.fillStyle = '#ff4e08';
    c.fillRect(0, 0, 128, 1024);
    c.fillStyle = '#ffedde';
    for (let i = 0; i < 7; i++) mark(c, 18, i * 154, 90);
  });
  tape.roughness = 0.25;
  const label = print(1024, 768, (c) => {
    c.fillStyle = '#fffcf4';
    c.fillRect(0, 0, 1024, 768);
    c.fillStyle = '#141414';
    mark(c, 52, 42, 88);
    c.font = 'bold 78px Arial';
    c.fillText('FLOW', 148, 115);
    c.font = 'bold 39px monospace';
    c.fillText('FLW-2404', 737, 98);
    c.fillRect(50, 156, 924, 5);
    c.fillRect(50, 486, 924, 4);
    c.font = 'bold 158px Arial';
    c.fillText('CGK  →  JKT', 47, 344, 914);
    c.font = 'bold 33px monospace';
    c.fillText('SOEKARNO-HATTA          TANJUNG PRIOK', 61, 432);
    barcode(c, 64, 551, 896, 154);
  });
  const stencil = print(512, 128, (c) => {
    c.fillStyle = '#201915';
    mark(c, 8, 0, 124);
    c.font = 'bold 109px Arial';
    c.fillText('FLOW', 153, 104);
  });
  stencil.alphaTest = 0.45;
  part(parcel, new T.PlaneGeometry(0.369, 0.092), stencil, 0.081, -0.21, 0.462);
  for (const s of [-1, 1])
    part(parcel, new T.PlaneGeometry(0.48, 0.12), stencil, 0.582 * s, -0.216, 0).rotation.y =
      (s * Math.PI) / 2;
  block(parcel, kraft, 0, 0, 0, 1.16, 0.804, 0.92, 0.019);
  block(parcel, finish(0x5c381d), 0, 0.402, 0, 1.13, 0.001, 0.006);
  block(parcel, tape, -0.253, 0, 0, 0.118, 0.81, 0.928, 0.005);
  block(parcel, tape, 0.413, 0, 0, 0.118, 0.81, 0.928, 0.005);
  part(parcel, new T.PlaneGeometry(0.494, 0.37), label, 0.084, 0.407, 0.08).rotation.x =
    -Math.PI / 2;
  part(parcel, new T.PlaneGeometry(0.46, 0.31), label, 0.086, 0.151, 0.465);
  return weld(parcel);
}
