import * as T from 'three';
import { part, pipe } from './fabrication';

// Each row follows a shallow bowed centre pane, two tight corner radii and
// the side lights. The normal field comes from the actual bent surface.
function pane(side: number) {
  const nx = side ? 16 : 80,
    ny = 12;
  const points: number[] = [],
    uv: number[] = [],
    faces: number[] = [];
  for (let j = 0; j <= ny; j++) {
    const v = j / ny;
    const w = 1.183 - 0.041 * v;
    const radius = 0.246 + 0.043 * v;
    const nose = -6.578 + 0.21 * v - 0.019 * Math.sin(v * Math.PI);
    for (let i = 0; i <= nx; i++) {
      const u = i / nx,
        t = u * 2 - 1;
      const y = 2.129 + 1.02 * v;
      if (side) {
        points.push(
          side * (w + 0.012 * Math.sin(Math.PI * u)),
          y,
          T.MathUtils.lerp(nose + radius, -4.83, u)
        );
      } else {
        const a = (Math.max(0, (Math.abs(t) - 0.7) / 0.3) * Math.PI) / 2;
        const f = Math.min(1, Math.abs(t) / 0.7);
        points.push(
          Math.sign(t) * ((w - radius) * f + radius * Math.sin(a)),
          y,
          nose + 0.054 * f * f + (radius - 0.054) * (1 - Math.cos(a))
        );
      }
      uv.push(u, v);
      if (i && j) {
        const d = j * (nx + 1) + i,
          b = d - nx - 1;
        if (side === -1) faces.push(b - 1, b, d, b - 1, d, d - 1);
        else faces.push(b - 1, d, b, b - 1, d - 1, d);
      }
    }
  }
  const g = new T.BufferGeometry();
  g.setAttribute('position', new T.Float32BufferAttribute(points, 3));
  g.setAttribute('uv', new T.Float32BufferAttribute(uv, 2));
  g.setIndex(faces);
  g.computeVertexNormals();
  return g;
}

export function glazing(body: T.Group, seal: T.Material) {
  const glass = new T.Group();
  body.add(glass);
  const night = { value: 0 };
  for (const side of [-1, 0, 1]) {
    const material = new T.ShaderMaterial({
      transparent: true,
      depthWrite: false,
      side: T.DoubleSide,
      forceSinglePass: false,
      uniforms: { night, front: { value: side === 0 ? 1 : 0 } },
      vertexShader: `
        varying vec3 direction, surface;
        varying vec2 st;
        void main() {
          vec4 world = modelMatrix * vec4(position, 1.);
          direction = world.xyz - cameraPosition;
          surface = mat3(modelMatrix) * normal;
          st = uv;
          gl_Position = projectionMatrix * viewMatrix * world;
        }`,
      fragmentShader: `
        uniform float night, front;
        varying vec3 direction, surface;
        varying vec2 st;
        float band(float y, float a, float b, float blur) {
          return smoothstep(a-blur,a+blur,y) * (1.-smoothstep(b-blur,b+blur,y));
        }
        void main() {
          if (!gl_FrontFacing) {
            gl_FragColor = vec4(.08,.115,.14,.62);
            return;
          }
          vec3 n = normalize(surface), v = normalize(direction);
          vec3 r = reflect(v,n);
          float fresnel = .045 + .955 * pow(1. - clamp(dot(n,-v),0.,1.), 5.);
          float x = atan(r.x,-r.z);
          // Skylights and mullions are in the world, independent of camera orbit.
          float h = r.y + .19 * r.x;
          float aa = max(.008, min(.035, fwidth(h)));
          vec3 sky = mix(vec3(.65,.76,.83), vec3(.15,.27,.42), smoothstep(.05,.85,h));
          vec3 reflected = mix(vec3(.075,.114,.145),sky,smoothstep(.01,.16,h));
          float beams = smoothstep(.01,.055,abs(fract(x*3.3)-.5));
          float lights = band(h,.29,.414,aa) + .6 * band(h,.435,.456,aa);
          reflected += vec3(.31,.345,.39) * lights * beams;
          reflected *= (1. - .56 * band(h,.18,.195,aa));
          reflected *= mix(1.,.34,night);
          reflected += night * vec3(.75,.29,.085) * band(h,.2,.22,aa) * beams;
          float shade = smoothstep(.67,.99,st.y);
          float gloss = clamp(.108 + fresnel * .82 + .086 * lights * beams,0.,.96);
          float bevel = 1. - smoothstep(.02, .15, min(min(st.x, 1.-st.x),min(st.y,1.-st.y)));
          float absorb = .23 + .38 * shade + .12 * bevel + .08 * night;
          float alpha = gloss + (1.-gloss)*absorb;
          vec3 tint = vec3(.016,.064,.088);
          vec3 result = mix(tint,reflected,gloss/alpha);
          vec2 d = min(st,1.-st) * vec2(mix(1.34,2.65,front),1.);
          float edge = min(d.x,d.y);
          float frit = 1.-smoothstep(.017,.023,edge);
          vec2 grain = fract(st * vec2(mix(125.,250.,front),94.))-.5;
          frit += (1.-smoothstep(.023,.052,edge)) * (1.-smoothstep(.18,.37,length(grain)));
          gl_FragColor = mix(vec4(result,alpha),vec4(.022,.032,.039,1.),clamp(frit,0.,1.));
        }`
    });
    part(glass, pane(side), material).renderOrder = 2;
  }
  for (const s of [-1, 1]) {
    pipe(
      body,
      seal,
      0.036,
      [s * 1.183, 2.125, -6.33],
      [s * 1.165, 2.6, -6.232],
      [s * 1.142, 3.15, -6.08]
    );
    pipe(
      body,
      seal,
      0.023,
      [s * 1.182, 2.137, -6.33],
      [s * 1.195, 2.137, -5.71],
      [s * 1.181, 2.137, -4.91]
    );
  }
  return night;
}
