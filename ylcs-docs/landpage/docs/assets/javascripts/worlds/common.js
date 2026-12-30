import { createFigureKit } from './figure.js';

export function createCommon(ctx) {
    const { THREE, lowPower, makeTexture, addGlow, softGlow, dotTexture, basePath } = ctx;
    const kit = createFigureKit({ THREE, lowPower, basePath });
    const TAU = Math.PI * 2;
    const clamp01 = (v) => Math.max(0, Math.min(1, v));
    const easeOut = (v) => 1 - Math.pow(1 - clamp01(v), 3);
    const lerp = (a, b, k) => a + (b - a) * k;

    const flat = (color, opts) => new THREE.MeshBasicMaterial(Object.assign({
        color, toneMapped: false, fog: false
    }, opts || {}));

    const add = (mesh, parent, x = 0, y = 0, z = 0) => {
        mesh.position.set(x, y, z);
        parent.add(mesh);
        return mesh;
    };

    const group = (parent, x = 0, y = 0, z = 0) => {
        const g = new THREE.Group();
        g.position.set(x, y, z);
        parent.add(g);
        return g;
    };

    const blob = (parent, x, y, z, rx, ry, rz, material, seg = 16) => {
        const m = new THREE.Mesh(new THREE.SphereGeometry(1, seg, Math.max(8, seg - 4)), material);
        m.position.set(x, y, z);
        m.scale.set(rx, ry, rz);
        parent.add(m);
        return m;
    };

    const lathe = (parent, x, y, z, profile, material, segments = 22) => {
        const geo = new THREE.LatheGeometry(profile.map((p) => new THREE.Vector2(p[0], p[1])), segments);
        const m = new THREE.Mesh(geo, material);
        m.position.set(x, y, z);
        parent.add(m);
        return m;
    };

    function curve2(ctrl, n = 22) {
        const v = ctrl.map((p) => new THREE.Vector3(p[0], p[1], p[2] || 0));
        const c = new THREE.CatmullRomCurve3(v, false, 'catmullrom', 0.5);
        return c.getPoints(n).map((p) => [p.x, p.y, p.z]);
    }

    function strip(pts, halfW, material, opts = {}) {
        const n = pts.length;
        const positions = [];
        const uvs = [];
        const colors = [];
        const index = [];
        const cA = opts.colors ? new THREE.Color(opts.colors[0]) : null;
        const cB = opts.colors ? new THREE.Color(opts.colors[1]) : null;
        for (let i = 0; i < n; i++) {
            const p = pts[i];
            const prev = pts[Math.max(0, i - 1)];
            const next = pts[Math.min(n - 1, i + 1)];
            let tx = next[0] - prev[0];
            let ty = next[1] - prev[1];
            const len = Math.hypot(tx, ty) || 1;
            tx /= len; ty /= len;
            const t = i / (n - 1);
            const w = typeof halfW === 'function' ? halfW(t) : (Array.isArray(halfW) ? halfW[i] : halfW);
            positions.push(p[0] - ty * w, p[1] + tx * w, p[2] || 0);
            positions.push(p[0] + ty * w, p[1] - tx * w, p[2] || 0);
            uvs.push(0, t, 1, t);
            if (cA && cB) {
                const c = cA.clone().lerp(cB, t);
                colors.push(c.r, c.g, c.b, c.r, c.g, c.b);
            }
        }
        for (let i = 0; i < n - 1; i++) {
            const a = i * 2;
            index.push(a, a + 1, a + 2, a + 1, a + 3, a + 2);
        }
        const geo = new THREE.BufferGeometry();
        geo.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
        geo.setAttribute('uv', new THREE.Float32BufferAttribute(uvs, 2));
        if (colors.length) geo.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));
        geo.setIndex(index);
        geo.computeVertexNormals();
        const mesh = new THREE.Mesh(geo, material);
        mesh.frustumCulled = false;
        return mesh;
    }

    function petalGeometry(len = 1, wide = 0.5, tip = 1) {
        const s = new THREE.Shape();
        s.moveTo(0, 0);
        s.bezierCurveTo(wide, len * 0.28, wide * 0.86, len * 0.78, 0, len * tip);
        s.bezierCurveTo(-wide * 0.86, len * 0.78, -wide, len * 0.28, 0, 0);
        return new THREE.ShapeGeometry(s, 8);
    }

    function screenLayer(texture, options = {}) {
        const material = new THREE.ShaderMaterial({
            transparent: true,
            depthTest: false,
            depthWrite: false,
            toneMapped: false,
            fog: false,
            uniforms: {
                uMap: { value: texture },
                uFrame: { value: new THREE.Vector4(1, 1, 0, 0) },
                uOpacity: { value: options.opacity ?? 1 }
            },
            vertexShader:  `
                uniform vec4 uFrame;
                varying vec2 vUv;
                void main() {
                    vUv = uv * uFrame.xy + uFrame.zw;
                    gl_Position = vec4(position.xy, 0.0, 1.0);
                }
            `,
            fragmentShader:  `
                uniform sampler2D uMap;
                uniform float uOpacity;
                varying vec2 vUv;
                void main() {
                    vec4 c = texture2D(uMap, vUv);
                    gl_FragColor = vec4(c.rgb, c.a * uOpacity);
                    #include <colorspace_fragment>
                }
            `
        });
        const mesh = new THREE.Mesh(new THREE.PlaneGeometry(2, 2), material);
        mesh.frustumCulled = false;
        mesh.renderOrder = options.order ?? 60;
        return mesh;
    }

    function vignetteAlpha(c, w, h, strength = 1, leftBias = 0.5) {
        const g = c.createRadialGradient(w * 0.58, h * 0.46, w * 0.22, w * 0.52, h * 0.5, Math.max(w, h) * 0.78);
        g.addColorStop(0, 'rgba(0,0,0,0)');
        g.addColorStop(0.62, `rgba(0,0,0,${0.1 * strength})`);
        g.addColorStop(1, `rgba(0,0,0,${0.44 * strength})`);
        c.fillStyle = g;
        c.fillRect(0, 0, w, h);
        if (leftBias > 0) {
            const lg = c.createLinearGradient(0, 0, w * 0.46, 0);
            lg.addColorStop(0, `rgba(0,0,0,${0.5 * strength * leftBias})`);
            lg.addColorStop(0.5, `rgba(0,0,0,${0.18 * strength * leftBias})`);
            lg.addColorStop(1, 'rgba(0,0,0,0)');
            c.fillStyle = lg;
            c.fillRect(0, 0, w, h);
        }
        const bg = c.createLinearGradient(0, h * 0.62, 0, h);
        bg.addColorStop(0, 'rgba(0,0,0,0)');
        bg.addColorStop(1, `rgba(0,0,0,${0.34 * strength})`);
        c.fillStyle = bg;
        c.fillRect(0, 0, w, h);
    }

    function makeFalling(opts) {
        const {
            count, yMin = -1.6, ySpan = 6, spreadX = 4, centerX = 0, zMin = -1, zSpan = 5,
            colors = ['#ffffff'], size = 4, opacity = 0.8,
            speedMin = 0.5, speedMax = 1.3, swayX = 0.35, swayZ = 0.18,
            flicker = 0, fall = 1, blending = THREE.AdditiveBlending
        } = opts;
        const positions = new Float32Array(count * 3);
        const speeds = new Float32Array(count);
        const phases = new Float32Array(count);
        const scales = new Float32Array(count);
        const cols = new Float32Array(count * 3);
        const palette = colors.map((c) => new THREE.Color(c));
        for (let i = 0; i < count; i++) {
            positions[i * 3] = centerX + (Math.random() * 2 - 1) * spreadX;
            positions[i * 3 + 1] = Math.random() * ySpan;
            positions[i * 3 + 2] = zMin + Math.random() * zSpan;
            speeds[i] = speedMin + Math.random() * (speedMax - speedMin);
            phases[i] = Math.random();
            scales[i] = 0.6 + Math.random() * 1.1;
            palette[i % palette.length].toArray(cols, i * 3);
        }
        const geo = new THREE.BufferGeometry();
        geo.setAttribute('position', new THREE.BufferAttribute(positions, 3));
        geo.setAttribute('aSpeed', new THREE.BufferAttribute(speeds, 1));
        geo.setAttribute('aPhase', new THREE.BufferAttribute(phases, 1));
        geo.setAttribute('aScale', new THREE.BufferAttribute(scales, 1));
        geo.setAttribute('aColor', new THREE.BufferAttribute(cols, 3));

        const uniforms = {
            uTime: { value: 0 },
            uFall: { value: fall },
            uBoost: { value: 1 },
            uOpacity: { value: opacity },
            uSize: { value: size },
            uFlicker: { value: flicker },
            uYMin: { value: yMin },
            uYSpan: { value: ySpan },
            uSway: { value: new THREE.Vector3(swayX, swayZ, 0) }
        };

        const material = new THREE.ShaderMaterial({
            transparent: true,
            depthWrite: false,
            blending,
            fog: false,
            uniforms,
            vertexShader:  `
                uniform float uTime;
                uniform float uFall;
                uniform float uBoost;
                uniform float uOpacity;
                uniform float uSize;
                uniform float uFlicker;
                uniform float uYMin;
                uniform float uYSpan;
                uniform vec3 uSway;
                attribute float aSpeed;
                attribute float aPhase;
                attribute float aScale;
                attribute vec3 aColor;
                varying vec3 vColor;
                varying float vAlpha;

                void main() {
                    vec3 p = position;
                    float t = uTime * uFall * uBoost;
                    float y = mod(position.y - t * aSpeed, uYSpan);
                    p.y = uYMin + y;
                    p.x += sin(t * 0.62 + aPhase * 6.283) * uSway.x;
                    p.z += cos(t * 0.51 + aPhase * 6.283) * uSway.y;
                    vec4 mv = modelViewMatrix * vec4(p, 1.0);
                    gl_Position = projectionMatrix * mv;
                    gl_PointSize = max(1.0, aScale * uSize * (12.0 / max(1.0, -mv.z)));
                    float k = y / uYSpan;
                    float fl = mix(1.0, 0.32 + 0.68 * sin(uTime * (1.1 + aPhase * 1.7) + aPhase * 12.0), uFlicker);
                    vAlpha = uOpacity * max(0.0, fl) * smoothstep(0.0, 0.05, k) * (1.0 - smoothstep(0.92, 1.0, k));
                    vColor = aColor;
                }
            `,
            fragmentShader:  `
                varying vec3 vColor;
                varying float vAlpha;
                void main() {
                    vec2 c = gl_PointCoord - vec2(0.5);
                    float d = dot(c, c);
                    if (d > 0.25) discard;
                    float core = smoothstep(0.25, 0.0, d);
                    core *= core;
                    gl_FragColor = vec4(vColor, core * vAlpha);
                    #include <colorspace_fragment>
                }
            `
        });

        const points = new THREE.Points(geo, material);
        points.frustumCulled = false;
        return { points, uniforms };
    }

    function makeBackdrop({ top, mid, bottom, accent, seed = 1, cloud = 0.5, bright = 1, vignette = 0.4, horizonY = 0.12 }) {
        const uniforms = {
            uTime: { value: 0 },
            uTop: { value: new THREE.Color(top) },
            uMid: { value: new THREE.Color(mid) },
            uBottom: { value: new THREE.Color(bottom) },
            uAccent: { value: new THREE.Color(accent) },
            uSeed: { value: seed },
            uCloud: { value: cloud },
            uBright: { value: bright },
            uVignette: { value: vignette },
            uHorizon: { value: horizonY }
        };
        const material = new THREE.ShaderMaterial({
            side: THREE.BackSide,
            depthWrite: false,
            depthTest: false,
            fog: false,
            toneMapped: false,
            uniforms,
            vertexShader:  `
                varying vec3 vDir;
                void main() {
                    vDir = normalize(position);
                    gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
                }
            `,
            fragmentShader:  `
                uniform float uTime;
                uniform vec3 uTop;
                uniform vec3 uMid;
                uniform vec3 uBottom;
                uniform vec3 uAccent;
                uniform float uSeed;
                uniform float uCloud;
                uniform float uBright;
                uniform float uVignette;
                uniform float uHorizon;
                varying vec3 vDir;

                float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
                float noise(vec2 p) {
                    vec2 i = floor(p); vec2 f = fract(p);
                    f = f * f * (3.0 - 2.0 * f);
                    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
                               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
                }
                float fbm(vec2 p) {
                    float v = 0.0; float a = 0.5;
                    for (int i = 0; i < 4; i++) { v += a * noise(p); p = p * 2.03 + vec2(7.1, 3.7); a *= 0.5; }
                    return v;
                }

                void main() {
                    vec3 d = normalize(vDir);
                    float h = d.y;
                    vec3 col = mix(uBottom, uMid, smoothstep(-0.55, uHorizon, h));
                    col = mix(col, uTop, smoothstep(uHorizon, 0.85, h));

                    vec2 q = d.xz * 2.4 + vec2(uSeed, -uSeed * 0.63) + d.y * 0.8;
                    float n = fbm(q + vec2(uTime * 0.015, 0.0));
                    float n2 = fbm(q * 2.3 - vec2(uTime * 0.022, uSeed));
                    col = mix(col, col + uAccent * 0.22, smoothstep(0.4, 0.85, n) * uCloud * (0.4 + 0.6 * n2));
                    col *= mix(1.0, 0.82, smoothstep(0.45, 0.95, n2) * uCloud * 0.6);

                    float edge = pow(1.0 - clamp(length(normalize(d.xz + vec2(0.0001)) * 0.9), 0.0, 1.0), 2.0);
                    col *= mix(1.0, 0.62, uVignette * edge * smoothstep(-0.4, 0.4, h));

                    gl_FragColor = vec4(col * uBright, 1.0);
                    #include <colorspace_fragment>
                }
            `
        });
        const mesh = new THREE.Mesh(new THREE.SphereGeometry(60, 32, 20), material);
        mesh.frustumCulled = false;
        mesh.renderOrder = -10;
        return { mesh, uniforms };
    }

    function glow(parent, color, scale, opacity, x, y, z) {
        const s = addGlow(parent, color, scale, opacity, x, y, z);
        s.material.toneMapped = false;
        return s;
    }

    return { kit, THREE, lowPower, basePath, makeTexture, addGlow, softGlow, dotTexture, TAU, clamp01, easeOut, lerp, flat, add, group, blob, lathe, curve2, strip, petalGeometry, screenLayer, vignetteAlpha, makeFalling, makeBackdrop, glow };
}
