import * as T from 'three';
import { headlamps, loadingBay } from './lighting';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import { buildParcel, buildTruck } from './truck';
import { block, finish, print, weld } from './fabrication';

const mix = T.MathUtils.lerp,
  ease = T.MathUtils.smoothstep;

// Soft floor occlusion plus individual tyre footprints, independent of light direction.
function footprint(width: number, length: number, weight: number) {
  const geometry = new T.PlaneGeometry(width, length);
  const material = new T.ShaderMaterial({
    depthWrite: false,
    transparent: true,
    uniforms: { weight: { value: weight } },
    vertexShader:
      'varying vec2 v; void main(){v=uv;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
    fragmentShader:
      'uniform float weight;varying vec2 v;void main(){vec2 d=abs(2.*v-1.);float a=1.-smoothstep(.0,1.,d.x);float b=1.-smoothstep(.49,1.,d.y);gl_FragColor=vec4(.035,.025,.02,weight*a*b);}'
  });
  const shadow = new T.Mesh(geometry, material);
  shadow.rotation.x = -Math.PI / 2;
  shadow.position.y = 0.001;
  return shadow;
}

function highway() {
  const road = new T.Group(),
    asphalt = print(512, 1024, (c) => {
      c.fillStyle = '#494a4d';
      c.fillRect(0, 0, 512, 1024);
      let seed = 4907;
      for (let i = 0; i < 95000; i++) {
        seed = (seed * 16807) % 2147483647;
        c.fillStyle = i % 2 ? '#ffffff18' : '#00000034';
        c.fillRect(seed % 512, (seed >> 9) % 1024, 1.5, 1.2);
      }
      for (const lane of [167, 345]) {
        const tread = c.createLinearGradient(lane - 50, 0, lane + 50, 0);
        tread.addColorStop(0, '#10111400');
        tread.addColorStop(0.5, '#10111455');
        tread.addColorStop(1, '#10111400');
        c.fillStyle = tread;
        c.fillRect(lane - 50, 0, 100, 1024);
      }
    }),
    paint = finish(0xe4e2da, 0.05),
    rail = finish(0xbabdc0, 0.69),
    reflector = finish(0xff611a);
  block(road, asphalt, 0, -0.116, 0, 5.76, 0.21, 17, 0.046);
  for (const s of [-1, 1]) {
    block(road, paint, s * 1.941, -0.009, 0, 0.092, 0.005, 16.96);
    for (let i = -20; i <= 20; i++) {
      block(road, paint, s * 2.181, -0.007, i * 0.403, 0.228, 0.006, 0.063).rotation.y = -s * 0.55;
    }
    for (let i = -4; i <= 4; i++) {
      block(road, rail, s * 2.661, 0.261, i * 1.991, 0.09, 0.544, 0.122);
      block(road, reflector, s * 2.652, 0.576, i * 1.991, 0.167, 0.102, 0.116);
    }
    for (const y of [0.314, 0.473]) block(road, rail, s * 2.58, y, 0, 0.084, 0.168, 16.87, 0.036);
  }
  const tile = asphalt.map!;
  tile.wrapT = T.RepeatWrapping;
  const posts = new T.Group();
  for (const mesh of [...road.children]) {
    if (
      mesh instanceof T.Mesh &&
      (mesh.material === reflector ||
        (mesh.material === rail && mesh.geometry.parameters.depth < 1))
    )
      posts.add(mesh);
  }
  road.add(weld(posts));
  return { deck: weld(road), tile, posts };
}

export function createStudio(canvas: HTMLCanvasElement) {
  const gl = canvas.getContext('webgl2', { alpha: true, antialias: true });
  if (!gl) throw Error('WebGL unavailable');
  const renderer = new T.WebGLRenderer({ canvas, context: gl, alpha: true, antialias: true });
  renderer.toneMapping = T.NeutralToneMapping;
  renderer.toneMappingExposure = 0.93;
  renderer.setClearColor(0, 0);
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.autoUpdate = false;
  let lastPose = -1,
    lastTravel = -1;
  renderer.shadowMap.type = T.PCFShadowMap;
  const camera = new T.PerspectiveCamera(30, 1, 0.1, 110);
  const scene = new T.Scene();
  const env = new RoomEnvironment();
  const pmrem = new T.PMREMGenerator(renderer);
  const probe = pmrem.fromScene(env, 0.025, 0.1, 100, { size: 128 });
  env.dispose();
  pmrem.dispose();
  scene.environment = probe.texture;
  scene.environmentIntensity = 0.84;
  const key = new T.DirectionalLight(0xfff9f1, 1.95);
  key.position.set(-4, 9, -7);
  key.castShadow = true;
  key.shadow.mapSize.set(1024, 1024);
  Object.assign(key.shadow.camera, { left: -9, right: 9, top: 9, bottom: -9, near: 0.3, far: 36 });
  key.shadow.normalBias = 0.012;
  key.shadow.bias = -0.00027;
  key.shadow.radius = 4;
  const rim = new T.DirectionalLight(0xdbe5ff, 1.64);
  rim.position.set(4, 6, 2);
  const back = new T.DirectionalLight(0xffedde, 0.83);
  back.position.set(-0.6, 0.2, 6);
  scene.add(key, rim, back, new T.HemisphereLight(0xffffff, 0xa08e76, 0.28));

  const { body, wheels, doors, load, lift, gate, lightCab, wipers, cargo } = buildTruck();
  const bay = loadingBay();
  const aimLights = headlamps(body);
  scene.add(bay);
  const parcel = buildParcel(),
    { deck: road, tile, posts } = highway();
  const floor = new T.Mesh(new T.PlaneGeometry(100, 100), new T.ShadowMaterial({ opacity: 0.13 }));
  floor.rotation.x = -Math.PI / 2;
  floor.position.y = -0.038;
  floor.receiveShadow = true;
  body.add(footprint(7.6, 17.5, 0.34), footprint(4.05, 16.4, 0.82));
  for (const w of wheels) {
    const shade = footprint(1.16, 1.28, 0.87);
    shade.position.set(w.position.x, 0.004, w.position.z);
    body.add(shade);
  }
  const parcelShade = footprint(1.94, 1.62, 0.6);
  scene.add(body, road, parcel, parcelShade, floor);
  const focus = new T.Vector3(),
    center = new T.Vector3();
  const corner = new T.Vector3();
  let width = 1,
    height = 1;
  let stillRatio = 1;
  function resize() {
    width = Math.max(canvas.clientWidth, 1);
    height = Math.max(canvas.clientHeight, 1);
    stillRatio = Math.min(
      Math.max(devicePixelRatio, 1.45),
      2,
      Math.sqrt(1800000 / (width * height))
    );
    renderer.setPixelRatio(stillRatio);
    renderer.setSize(width, height, false);
    camera.aspect = width / height;
  }
  // Frame the model from its real projected extents, including the lifted box.
  function frame(span: number, high: number, long: number, padding: number) {
    camera.clearViewOffset();
    camera.zoom = 1;
    camera.updateProjectionMatrix();
    camera.updateMatrixWorld();
    let left = Infinity,
      right = -Infinity,
      low = Infinity,
      top = -Infinity;
    for (const x of [-span, span])
      for (const y of [0, high])
        for (const z of [-long, long]) {
          corner.set(x, y, z).add(center).project(camera);
          left = Math.min(left, corner.x);
          right = Math.max(right, corner.x);
          low = Math.min(low, corner.y);
          top = Math.max(top, corner.y);
        }
    const zoom = padding * Math.min(2 / (right - left), 2 / (top - low));
    camera.zoom = zoom;
    camera.setViewOffset(
      width,
      height,
      (left + right) * width * 0.25 * zoom,
      -(low + top) * height * 0.25 * zoom,
      width,
      height
    );
  }
  const daylight = new T.Color(0xfff9f1),
    moonlight = new T.Color(0xacc6ff);
  const skylight = new T.Color(0xdbe5ff),
    sunset = new T.Color(0xff8441);
  function render(p: number, spin = 0, dark = 0, moving = false, close = 0, mileage = 0, wipe = 0) {
    // Lower the pixel cost of motion on slow GPUs, then settle at full resolution.
    const ratio = moving ? Math.min(stillRatio, Math.sqrt(420000 / (width * height))) : stillRatio;
    if (renderer.getPixelRatio() !== ratio) renderer.setPixelRatio(ratio);
    scene.environmentIntensity = mix(0.92, 0.32, dark);
    key.color.copy(daylight).lerp(moonlight, dark);
    key.intensity = mix(1.94, 1.1, dark);
    rim.color.copy(skylight).lerp(sunset, dark);
    rim.intensity = mix(1.6, 3.9, dark);
    back.intensity = mix(0.88, 1.84, dark);
    // Orbit changes only the camera. Reuse the shadow map until a physical part moves.
    renderer.shadowMap.needsUpdate =
      lastPose !== p || lastTravel !== mileage || wipe > 0 || wipers[0]!.rotation.z > 0;
    lastTravel = mileage;
    lastPose = p;
    for (const wiper of wipers) wiper.rotation.z = 1.28 * wipe;
    const hoist = ease(p, 0.36, 1) * (1 - ease(p, 1, 1.42));
    const cruise = ease(p, 1.43, 2) * (1 - ease(p, 2, 2.72));
    const dock = ease(p, 2.01, 3);
    const exit = ease(p, 3.03, 3.96);
    const open = ease(p, 2.5, 2.86);
    cargo.visible = open > 0;
    const travel = mileage + 28 * ease(p, 1.41, 2.85) + 31 * ease(p, 3.54, 3.99);

    load.position.y = 1.48 * hoist;
    const sway = Math.sin(hoist * Math.PI) * 0.045;
    load.position.x = lift.position.x = sway;
    load.rotation.z = lift.rotation.z = -0.004 * Math.sin(hoist * Math.PI * 2);
    lift.position.y = 4.065 + load.position.y + 7 * (1 - ease(p, 0.04, 0.35) + ease(p, 1.44, 1.68));
    lift.visible = p > 0.07 && p < 1.68;
    doors.forEach((door, i) => {
      door.rotation.y = (i === 0 ? -1 : 1) * 2.24 * open;
    });
    wheels.forEach((w) => {
      w.rotation.x = -travel / 0.528;
    });
    bay.material.opacity = 0.48 * (1 - cruise) * (1 - exit);
    bay.visible = bay.material.opacity > 0.001;
    road.visible = cruise > 0.002;
    tile.offset.y = travel / 17;
    posts.position.z = ((travel + 0.9955) % 1.991) - 0.9955;
    road.position.y = -3 * (1 - cruise);
    road.scale.x = 0.12 + 0.88 * cruise;
    body.visible = p < 3.99;
    body.position.z = -31 * ease(p, 3.54, 3.99);
    gate.visible = p > 2.72;
    gate.position.set(0, 1.255 - 1.19 * ease(p, 3.12, 3.52), 6.55);
    gate.scale.z = Math.max(0.01, ease(p, 2.72, 2.9));
    parcel.visible = p > 2.48;
    parcel.position.set(
      0,
      gate.position.y + 0.454 - 0.112 * ease(p, 3.52, 3.8),
      5.93 + 1.43 * ease(p, 2.83, 3.0) + 1.7 * ease(p, 3.4, 3.85)
    );
    parcel.rotation.y = -exit * 0.49;
    parcelShade.visible = parcel.visible;
    parcelShade.position.z = parcel.position.z;
    floor.material.opacity = (0.115 + dark * 0.11) * (1 - dock) * (1 - cruise) + 0.08 * exit;
    parcelShade.material.uniforms.weight!.value = 0.57 * exit;
    const angle =
      0.55 + 0.69 * ease(p, 0, 1) + 0.87 * ease(p, 1, 2) + 0.736 * dock + 0.29 * exit + spin;
    const sweep = Math.sin(Math.PI * ease(p, 1, 2));
    const elevation =
      0.128 + 0.119 * hoist + 0.69 * cruise + 0.123 * dock + 0.37 * exit - 0.28 * sweep;
    const distance = mix(16.9 + 5.4 * hoist + 7.4 * cruise, 4.28, exit);
    center.set(0, 0, mix(0, parcel.position.z, exit));
    focus.set(0, mix(2.01 + 0.87 * hoist, 0.42, exit), center.z);
    camera.position
      .set(
        -Math.sin(angle) * Math.cos(elevation),
        Math.sin(elevation),
        -Math.cos(angle) * Math.cos(elevation)
      )
      .multiplyScalar(distance)
      .add(focus);
    camera.lookAt(focus);
    frame(
      mix(1.394 + 1.86 * dock + 1.34 * cruise, 0.817, exit),
      mix(4.1 + 2.42 * hoist, 0.852, exit),
      mix(6.78 + 1.88 * cruise + 0.91 * dock, 0.757, exit),
      0.912 - 0.03 * hoist - 0.02 * cruise - 0.118 * dock + 0.067 * exit
    );
    if (close > 0) {
      // Ease from the perspective-correct full truck framing to the glass.
      // Blend focal length logarithmically to keep the push-in speed uniform.
      const zoom = camera.zoom;
      const dx = camera.view!.offsetX,
        dy = camera.view!.offsetY;
      const yaw = 0.13 + T.MathUtils.clamp(spin, -1.2, 1.2);
      const lens = corner.set(-Math.sin(yaw) * 5.1, 2.91, -5.98 - Math.cos(yaw) * 5.1);
      camera.position.lerp(lens, close);
      focus.lerp(corner.set(0, 2.55, -5.98), close);
      camera.lookAt(focus);
      camera.zoom = zoom * Math.pow(Math.min(1.74, camera.aspect * 1.055) / zoom, close);
      camera.setViewOffset(width, height, dx * (1 - close), dy * (1 - close), width, height);
    }
    if (p > 1.49 && p < 2.51) {
      // The position follows the front corner of the container in screen space.
      corner.set(0, 4.1, -2.15).project(camera);
      canvas.parentElement?.style.setProperty('--gps-x', 50 + 50 * corner.x + '%');
      canvas.parentElement?.style.setProperty('--gps-y', 50 - 50 * corner.y + '%');
    }
    lightCab(dark);
    aimLights(camera, dark);
    renderer.render(scene, camera);
  }
  function dispose() {
    const assets = new Set<T.BufferGeometry | T.Material | T.Texture>();
    scene.traverse((m) => {
      if (!(m instanceof T.Mesh)) return;
      assets.add(m.geometry);
      assets.add(m.material);
      if (m.material.map) assets.add(m.material.map);
      if (m.material.bumpMap) assets.add(m.material.bumpMap);
      if (m.material.roughnessMap) assets.add(m.material.roughnessMap);
      if (m.material.envMap) assets.add(m.material.envMap);
    });
    assets.forEach((a) => a.dispose());
    key.shadow.dispose();
    probe.dispose();
    renderer.dispose();
  }
  return { render, resize, dispose };
}
export type Studio = ReturnType<typeof createStudio>;
