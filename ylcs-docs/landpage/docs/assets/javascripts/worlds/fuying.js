import { addLotusStamens, createMarshLotuses, lotusPetalGeometry, lotusPetalMaterial } from './fuying-lotuses.js';
import { createMarshBanks } from './fuying-marsh.js';

export function createFuyingWorld(c) {
    const { THREE, lowPower, makeTexture, TAU, easeOut, lerp, flat, group, blob, screenLayer, vignetteAlpha, makeFalling, makeBackdrop, glow } = c;
    const g0 = new THREE.Group();
    g0.position.set(0, 1.95, 0);
    const core = group(g0, -0.4, -0.2, 0);
    core.scale.setScalar(1.25);

    const backdrop = makeBackdrop({
        top: '#181831', mid: '#564d61', bottom: '#102c35', accent: '#ebaf9c',
        seed: 21.4, cloud: 0.76, vignette: 0.6, horizonY: 0.02
    });
    g0.add(backdrop.mesh);
    const horizonTexture = makeTexture(1024, 256, (ctx, w, h) => {
        const dusk = ctx.createRadialGradient(w * 0.62, h * 0.40, 5, w * 0.62, h * 0.40, w * 0.53);
        dusk.addColorStop(0, 'rgba(239,175,148,0.72)');
        dusk.addColorStop(0.46, 'rgba(164,120,135,0.46)');
        dusk.addColorStop(1, 'rgba(89,102,136,0)');
        const skyEdge = ctx.createLinearGradient(0, 0, 0, h);
        skyEdge.addColorStop(0, 'transparent');
        skyEdge.addColorStop(0.31, '#fff');
        skyEdge.addColorStop(0.68, '#fff');
        skyEdge.addColorStop(1, 'transparent');
        ctx.fillStyle = dusk;
        ctx.fillRect(0, 0, w, h);
        ctx.globalCompositeOperation = 'destination-in';
        ctx.fillStyle = skyEdge;
        ctx.fillRect(0, 0, w, h);
        ctx.globalCompositeOperation = 'source-over';
        for (let layer = 0; layer < 3; layer++) {
            ctx.fillStyle = ['#695967', '#454951', '#2a4145'][layer];
            ctx.beginPath();
            ctx.moveTo(0, h);
            for (let x = 0; x <= w; x += 3) {
                const ridge = Math.sin(x * 0.011 + layer * 1.5) * 19 + Math.cos(x * 0.026 - layer) * 8;
                const thicket = Math.sin(x * 0.117 + layer * 3) * 3 + Math.sin(x * 0.271 + Math.sin(x * 0.052) * 2) * 1.8;
                const y = h * (0.31 + layer * 0.16) + ridge + thicket * (0.7 + layer * 0.35);
                ctx.lineTo(x, y);
            }
            ctx.lineTo(w, h);
            ctx.fill();
        }
        const fade = ctx.createLinearGradient(0, h * 0.66, 0, h);
        fade.addColorStop(0, '#ffffff');
        fade.addColorStop(1, 'transparent');
        ctx.globalCompositeOperation = 'destination-in';
        ctx.fillStyle = fade;
        ctx.fillRect(0, 0, w, h);
    });
    const horizon = new THREE.Mesh(new THREE.PlaneGeometry(65, 9.0),
        flat('#c0d6d7', { map: horizonTexture, transparent: true, opacity: 0.73, depthWrite: false }));
    horizon.position.set(0, 0.07, -25);
    horizon.renderOrder = -1;
    core.add(horizon);

    const waterUniforms = {
        uTime: { value: 0 },
        uRipple: { value: new THREE.Vector3(0, 0, -100) },
        uGlow: { value: 0 }
    };
    const waterMat = new THREE.ShaderMaterial({
        transparent: true,
        depthWrite: false,
        fog: false,
        toneMapped: false,
        uniforms: waterUniforms,
        vertexShader: `
            varying vec2 vUv;
            varying vec3 vWorld;
            void main() {
                vUv = uv;
                vec4 w = modelMatrix * vec4(position, 1.0);
                vWorld = w.xyz;
                gl_Position = projectionMatrix * viewMatrix * w;
            }
        `,
        fragmentShader: `
            uniform float uTime;
            uniform vec3 uRipple;
            uniform float uGlow;
            varying vec2 vUv;
            varying vec3 vWorld;

            float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
            float noise(vec2 p) {
                vec2 i = floor(p); vec2 f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
                           mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
            }
            float fbm(vec2 p) {
                float v = 0.0; float a = 0.5;
                for (int i = 0; i < 4; i++) { v += a * noise(p); p = p * 2.03 + vec2(5.1, 2.7); a *= 0.5; }
                return v;
            }

            void main() {
                vec2 p = vWorld.xz * 0.5;
                float t = uTime * 0.05;
                vec2 warp = vec2(fbm(p + vec2(t, 0.0)), fbm(p + vec2(3.7, -t)));
                float v = fbm(p * 1.6 + warp * 1.4 + vec2(0.0, t * 0.8));
                vec3 deep = vec3(0.018, 0.085, 0.095);
                vec3 mid = vec3(0.045, 0.165, 0.175);
                vec3 purple = vec3(0.135, 0.085, 0.195);
                vec3 col = mix(deep, mid, smoothstep(0.25, 0.72, v));
                col = mix(col, purple, smoothstep(0.55, 0.9, fbm(p * 2.2 - warp * 2.0 + vec2(5.0, 1.0))) * 0.55);
                float caustic = smoothstep(0.62, 0.92, fbm(p * 4.4 + warp * 2.6));
                col += vec3(0.09, 0.22, 0.22) * caustic * 0.85;
                float channel = sin(p.y * 0.46 + 0.37) * 1.74 + sin(p.y * 0.83) * 0.45;
                float fringe = smoothstep(0.71, 2.0, abs(p.x - channel) + fbm(p * 1.8) * 0.54);
                float silt = fbm(p * 7.6 + vec2(7.0, 2.0));
                col = mix(col, vec3(0.030, 0.067, 0.049) + vec3(0.11, 0.17, 0.10) * silt, fringe * 0.58);
                float glancing = pow(1.0 - max(0.0, normalize(cameraPosition - vWorld).y), 3.0);
                col += vec3(0.073, 0.13, 0.15) * glancing * (1.0 - fringe) *
                    (0.45 + 0.55 * sin(p.y * 88.0 + p.x * 2.0 - uTime * 0.71));
                float reflectedSky = glancing * (1.0 - smoothstep(-14.0, 1.0, vWorld.z))
                    * exp(-abs(vWorld.x - 2.8 + warp.x * 3.0) * 0.09);
                float bands = 0.42 + 0.58 * smoothstep(-0.55, 0.84, sin(p.y * 74.0 + warp.y * 6.0 - uTime * 0.86));
                col += vec3(0.25, 0.137, 0.141) * reflectedSky * bands;

                vec2 lp = vWorld.xz - vec2(0.2, -0.2);
                float d2 = dot(lp, lp);
                col += vec3(0.66, 0.82, 0.72) * (0.14 + 0.22 * uGlow) * exp(-d2 * 0.55);
                col += vec3(0.5, 0.7, 0.62) * exp(-d2 * 2.2) * 0.16;

                float age = uTime - uRipple.z;
                if (uRipple.z > -50.0 && age >= 0.0 && age < 3.4) {
                    float d = length(vWorld.xz - uRipple.xy);
                    float front = age * 1.0;
                    float ring = exp(-pow((d - front) / (0.14 + age * 0.06), 2.0));
                    col += vec3(0.5, 0.88, 0.84) * ring * (1.0 - smoothstep(2.0, 3.4, age));
                }

                float r = length(vUv - 0.5) * 2.0;
                float edge = 1.0 - smoothstep(0.5, 1.0, r);
                gl_FragColor = vec4(col, mix(0.5, 1.0, edge));
                #include <colorspace_fragment>
            }
        `
    });
    const water = new THREE.Mesh(new THREE.PlaneGeometry(53, 45, 1, 1), waterMat);
    water.rotation.x = -Math.PI / 2;
    water.position.set(0.3, -0.9, -10);
    core.add(water);

    const WATER_Y = -0.9;
    const BED_Y = -2.5;

    const petalRows = lowPower ? 15 : 26;
    const petalColumns = lowPower ? 8 : 14;
    const petalGeoOuter = lotusPetalGeometry(THREE, 1.72, 0.62, petalRows, petalColumns, 0.14);
    const petalGeoMid = lotusPetalGeometry(THREE, 1.46, 0.52, petalRows, petalColumns, 0.10);
    const petalGeoInner = lotusPetalGeometry(THREE, 1.12, 0.4, petalRows, petalColumns, 0.06);
    const petalGeoCore = lotusPetalGeometry(THREE, 0.62, 0.24, petalRows, petalColumns, 0.04);
    const matOuter = lotusPetalMaterial(c);
    const matInner = matOuter.clone();
    matInner.color.set('#fff5df');
    matInner.emissiveIntensity = 0.52;

    const lotus = group(core, 0.3, -0.3, 0.2);
    const petalNodes = [];
    function ring(geo, material, count, length, tilt, azimuthOffset) {
        for (let i = 0; i < count; i++) {
            const pivot = new THREE.Group();
            const phase = i * 2.39 + count;
            pivot.rotation.y = azimuthOffset + (i / count) * TAU + Math.sin(phase) * 0.055;
            lotus.add(pivot);
            const petal = new THREE.Mesh(geo, material);
            const restTilt = tilt + Math.cos(phase) * 0.045;
            petal.rotation.x = restTilt;
            petal.position.set(0, -length * 0.1, 0.02);
            petal.scale.x = 0.98 + Math.sin(phase) * 0.075;
            pivot.add(petal);
            petalNodes.push({ petal, pivot, tilt: restTilt, length, phase });
        }
    }
    ring(petalGeoOuter, matOuter, 8, 1.72, 0.84, 0.2);
    ring(petalGeoMid, matOuter, 8, 1.46, 0.56, 0.5);
    ring(petalGeoInner, matInner, 7, 1.12, 0.28, 0.15);
    ring(petalGeoCore, matInner, 5, 0.62, 0.12, 0.35);

    const lotusCoreMat = new THREE.MeshStandardMaterial({ color: '#d4ba70', emissive: '#ac7b31', emissiveIntensity: 0.3, roughness: 0.83 });
    blob(lotus, 0, 0.22, 0, 0.145, 0.095, 0.145, lotusCoreMat, 18);
    addLotusStamens(c, lotus);
    const coreGlow = glow(lotus, 0xffe8a6, 1.1, 0.55, 0, 0.24, 0.06);
    const coreGlow2 = glow(lotus, 0xe8f6c8, 2.6, 0.24, 0, 0.26, 0.02);
    const coreGlow3 = glow(lotus, 0xd9f5ff, 5.2, 0.12, 0, 0.3, -0.1);
    const coreGlowTop = glow(lotus, 0xffe8a6, 1.9, 0.2, 0, 0.72, 0.38);
    const coreGlowRim = glow(lotus, 0xdff6ff, 3.0, 0.12, 0, 0.5, 0.5);
    const lotusUnder = glow(core, 0x9fe6d0, 2.0, 0.2, 0.3, -0.84, 0.2);
    lotusUnder.scale.set(3.0, 1.2, 1);

    function bud(x, y, z, sc, openAmount) {
        const g = group(core, x, y, z);
        g.scale.setScalar(sc);
        for (let i = 0; i < 11; i++) {
            const outer = i < 6;
            const pivot = new THREE.Group();
            pivot.rotation.y = outer ? i / 6 * TAU : (i - 6) / 5 * TAU + 0.3;
            g.add(pivot);
            const petal = new THREE.Mesh(outer ? petalGeoMid : petalGeoInner, outer ? matOuter : matInner);
            petal.rotation.x = openAmount * (outer ? 1.55 : 0.8);
            petal.position.set(0, -0.08, 0.05);
            pivot.add(petal);
        }
        blob(g, 0, 0.16, 0, 0.16, 0.18, 0.16, flat('#fff3cf'), 12);
        glow(g, 0xffe8a6, 1.2, 0.34, 0, 0.2, 0.05);
        return { blossom: g, y };
    }
    const buds = [
        bud(-1.7, -0.72, 0.7, 0.38, 0.78), bud(1.81, -0.72, 0.25, 0.36, 0.88),
        bud(-0.95, -0.77, -0.9, 0.22, 0.29), bud(1.29, -0.75, -1.62, 0.25, 0.66),
        bud(-2.72, -0.76, -1.22, 0.23, 0.63), bud(2.65, -0.76, -1.2, 0.25, 0.57),
        bud(-1.52, -0.78, -2.48, 0.23, 0.68), bud(0.13, -0.79, -2.89, 0.20, 0.44),
        bud(2.48, -0.8, -2.96, 0.22, 0.73)
    ];

    const padGeo = new THREE.CircleGeometry(1, 48, 0.27, TAU - 0.54);
    const padTexture = makeTexture(384, 384, (ctx, w, h) => {
        const leaf = ctx.createRadialGradient(w * 0.5, h * 0.5, 0, w * 0.5, h * 0.5, w * 0.5);
        leaf.addColorStop(0, '#c5d8a8');
        leaf.addColorStop(0.32, '#adc5a2');
        leaf.addColorStop(0.93, '#5b8b78');
        leaf.addColorStop(1, '#91a78b');
        ctx.fillStyle = leaf;
        ctx.fillRect(0, 0, w, h);
        ctx.strokeStyle = 'rgba(208,232,189,0.27)';
        for (let i = 0; i < 25; i++) {
            const angle = i / 25 * TAU;
            ctx.beginPath();
            ctx.moveTo(w * 0.5, h * 0.5);
            ctx.quadraticCurveTo(w * (0.5 + 0.24 * Math.cos(angle + 0.1)), h * (0.5 + 0.24 * Math.sin(angle + 0.1)),
                w * (0.5 + 0.5 * Math.cos(angle)), h * (0.5 + 0.5 * Math.sin(angle)));
            ctx.stroke();
        }
    });
    const padMatA = flat('#244a3e', { map: padTexture, side: THREE.DoubleSide, transparent: true, opacity: 0.96 });
    const padMatB = flat('#2d5547', { map: padTexture, side: THREE.DoubleSide, transparent: true, opacity: 0.92 });
    const padMatC = flat('#1b3d34', { map: padTexture, side: THREE.DoubleSide, transparent: true, opacity: 0.96 });
    const padSpecs = [
        [-2.9, -0.86, -0.6, 1.5, 0.4, 0],
        [2.7, -0.88, -1.2, 1.75, 2.6, 1],
        [-1.2, -0.87, -2.6, 1.3, 4.1, 2],
        [1.5, -0.9, -3.4, 1.9, 1.2, 1],
        [-3.6, -0.9, -2.2, 1.1, 3.4, 0],
        [3.9, -0.9, -3.0, 1.2, 5.0, 2],
        [0.4, -0.88, -4.6, 2.2, 0.9, 0],
        [-2.0, -0.92, -4.4, 1.6, 2.2, 2],
        [2.3, -0.86, 0.9, 1.15, 3.9, 1],
        [-2.5, -0.87, 1.3, 0.95, 1.6, 0]
    ];
    const padGroups = [padMatA, padMatB, padMatC];
    const pads = [];
    padSpecs.forEach(([x, y, z, s, rot, mi]) => {
        const pad = new THREE.Mesh(padGeo, padGroups[mi]);
        pad.position.set(x, Math.max(y, WATER_Y + 0.022), z);
        pad.rotation.x = -Math.PI / 2;
        pad.rotation.z = rot;
        pad.scale.setScalar(s);
        core.add(pad);
        pads.push({ pad, rot, phase: x * 1.3 + z });
    });
    const marshLotuses = createMarshLotuses(c, core, WATER_Y, padGeo, padTexture);

    const plantUniforms = {
        uTime: { value: 0 },
        uRustle: { value: 0 },
        uWaterY: { value: WATER_Y },
        uLotus: { value: new THREE.Vector3(0.3, -0.1, 0.2) },
        uLotusGlow: { value: 0.35 },
        uFly: { value: Array.from({ length: 8 }, () => new THREE.Vector4(0, -9, 0, 0)) }
    };
    const plantMat = new THREE.ShaderMaterial({
        side: THREE.DoubleSide,
        fog: false,
        toneMapped: false,
        uniforms: plantUniforms,
        vertexShader: `
            uniform float uTime;
            uniform float uRustle;
            attribute vec3 aRoot;
            attribute vec4 aParam;
            attribute float aRidge;
            varying vec3 vPos;
            varying vec4 vParam;
            varying float vRidge;
            void main() {
                float t = aParam.x;
                float ph = aParam.y;
                float amp = aParam.w;
                float k = t * t;
                float w1 = sin(uTime * 0.52 + ph + aRoot.x * 0.7);
                float w2 = sin(uTime * 0.9 + ph * 1.7 + aRoot.z * 0.5);
                float w3 = cos(uTime * 0.37 + ph * 0.6);
                float ru = uRustle * sin(uTime * 5.0 + ph * 3.0) * 0.35;
                vec3 p = position;
                p.x += (w1 * 0.55 + w2 * 0.22 + ru) * amp * k;
                p.z += (w3 * 0.4 + w2 * 0.15) * amp * k;
                p.y -= (abs(w1) * 0.5 + abs(ru)) * amp * k * 0.25;
                vPos = p;
                vParam = aParam;
                vRidge = aRidge;
                gl_Position = projectionMatrix * modelViewMatrix * vec4(p, 1.0);
            }
        `,
        fragmentShader: `
            uniform float uWaterY;
            uniform vec3 uLotus;
            uniform float uLotusGlow;
            uniform vec4 uFly[8];
            varying vec3 vPos;
            varying vec4 vParam;
            varying float vRidge;
            void main() {
                float t = vParam.x;
                vec3 base = mix(vec3(0.007, 0.030, 0.028), vec3(0.022, 0.072, 0.064), vParam.z);
                base = mix(base, vec3(0.012, 0.056, 0.068), smoothstep(0.55, 1.0, vParam.z));
                base *= mix(0.38, 1.0, t);
                float sub = 1.0 - smoothstep(uWaterY - 1.5, uWaterY, vPos.y);
                base = mix(base, base * vec3(0.45, 0.72, 0.74), sub);
                float dl = distance(vPos, uLotus);
                float lit = exp(-dl * dl * 0.28) * (0.26 + 0.5 * uLotusGlow);
                vec3 col = base + vec3(0.42, 0.86, 0.72) * lit * (0.25 + 0.75 * t) * (1.0 - 0.6 * sub);
                float vein = pow(max(vRidge, 0.0), 9.0) * sin(t * 3.14159);
                col = col * (0.68 + vRidge * 0.32) + vec3(0.044, 0.095, 0.079) * vein;
                for (int i = 0; i < 8; i++) {
                    vec3 dv = vPos - uFly[i].xyz;
                    col += vec3(0.62, 0.92, 0.34) * exp(-dot(dv, dv) * 1.6) * uFly[i].w * (0.3 + 0.7 * t);
                }
                float far = 1.0 - smoothstep(-6.5, -2.0, vPos.z);
                col = mix(col, vec3(0.008, 0.030, 0.036), far * 0.55);
                gl_FragColor = vec4(col, 1.0);
                #include <colorspace_fragment>
            }
        `
    });

    const pPos = [];
    const pRoot = [];
    const pParam = [];
    const pRidge = [];
    const pIndex = [];
    const perchBlades = [];

    const profiles = [
        (t) => (0.82 + 0.18 * Math.sin(t * Math.PI)) * (1 - Math.pow(t, 9)),
        (t) => 1 - 0.86 * t,
        (t) => 0.06 + 0.94 * Math.sin(Math.pow(t, 0.75) * Math.PI)
    ];

    function addBlade(rx, rz, len, halfW, leanYaw, lean, curl, segs, phase, tone, amp, kind, rootY = BED_Y) {
        const base = pPos.length / 3;
        const dx = Math.cos(leanYaw);
        const dz = Math.sin(leanYaw);
        const wy = leanYaw + (Math.random() - 0.5) * 1.6;
        const wx = Math.cos(wy);
        const wz = Math.sin(wy);
        const centers = [];
        for (let i = 0; i <= segs; i++) {
            const t = i / segs;
            const off = (lean * t * t + curl * t * t * t) * len;
            const cx = rx + dx * off;
            const cz = rz + dz * off;
            const cy = rootY + len * t * (1 - 0.22 * Math.abs(lean) * t);
            const w = halfW * profiles[kind](t);
            const fold = w * Math.sin(t * Math.PI) * 0.46;
            const mx = cx - wz * fold;
            const mz = cz + wx * fold;
            centers.push([mx, cy, mz, t]);
            pPos.push(cx - wx * w, cy, cz - wz * w, mx, cy, mz, cx + wx * w, cy, cz + wz * w);
            pRoot.push(rx, rootY, rz, rx, rootY, rz, rx, rootY, rz);
            pParam.push(t, phase, tone, amp, t, phase, tone, amp, t, phase, tone, amp);
            pRidge.push(0, 1, 0);
            if (i < segs) {
                const a = base + i * 3;
                pIndex.push(a, a + 1, a + 3, a + 1, a + 4, a + 3);
                pIndex.push(a + 1, a + 2, a + 4, a + 2, a + 5, a + 4);
            }
        }
        return { rootX: rx, rootZ: rz, phase, amp, centers };
    }

    function addDisc(cx, cy, cz, r, segs, tone, rot) {
        const base = pPos.length / 3;
        pPos.push(cx, cy, cz);
        pRoot.push(cx, cy, cz);
        pParam.push(0.5, 0, tone, 0);
        pRidge.push(0);
        for (let i = 0; i < segs; i++) {
            const a = rot + (i / segs) * TAU;
            const rr = r * (i % 2 ? 0.84 : 1);
            pPos.push(cx + Math.cos(a) * rr, cy, cz + Math.sin(a) * rr);
            pRoot.push(cx, cy, cz);
            pParam.push(0.5, 0, tone, 0);
            pRidge.push(0);
        }
        for (let i = 0; i < segs; i++) pIndex.push(base, base + 1 + i, base + 1 + ((i + 1) % segs));
    }

    const plantClusters = [
        [-5.2, -4.6, 1.4, 16, 0, 2.2, 3.4],
        [-3.2, -5.2, 1.5, 18, 0, 2.0, 3.2],
        [-1.0, -5.6, 1.4, 16, 1, 2.0, 3.0],
        [1.4, -5.4, 1.5, 18, 0, 2.2, 3.4],
        [3.6, -4.8, 1.4, 16, 1, 2.0, 3.0],
        [5.4, -4.2, 1.3, 14, 0, 2.0, 3.2],
        [-4.6, -2.6, 1.2, 14, 1, 1.8, 2.8],
        [4.8, -2.4, 1.2, 14, 1, 1.8, 2.8],
        [-2.4, -3.6, 1.1, 12, 2, 1.3, 1.9],
        [2.6, -3.4, 1.1, 12, 2, 1.3, 1.9],
        [-5.6, -0.8, 1.0, 12, 0, 1.6, 2.4],
        [5.6, -0.6, 1.0, 12, 0, 1.6, 2.4],
        [-3.9, -1.2, 0.9, 10, 2, 1.1, 1.6],
        [4.1, -1.0, 0.9, 10, 2, 1.1, 1.6],
        [-4.4, 1.6, 0.9, 10, 0, 1.0, 1.5],
        [4.4, 1.8, 0.9, 10, 0, 1.0, 1.5],
        [-2.7, 2.4, 0.8, 8, 1, 0.8, 1.2],
        [2.9, 2.6, 0.8, 8, 1, 0.8, 1.2],
        [-8.4, 1.4, 1.9, 18, 1, 1.9, 3.1], [8.4, 1.0, 1.7, 16, 0, 2.0, 3.1],
        [-7.1, -7.9, 2.3, 18, 1, 1.7, 3.4], [6.4, -9.2, 2.1, 17, 0, 2.0, 3.8],
        [-3.9, -12.0, 2.5, 20, 0, 2.0, 3.4], [2.8, -13.0, 2.6, 21, 1, 2.0, 3.7],
        [-8.0, -16.5, 2.8, 19, 0, 2.5, 4.1], [7.9, -18.0, 3.0, 22, 1, 2.3, 4.3]
    ];
    const plantDensity = lowPower ? 1.05 : 1.75;
    plantClusters.forEach(([cx, cz, rad, count, kind, lenMin, lenMax]) => {
        const n = Math.max(4, Math.round(count * plantDensity));
        for (let i = 0; i < n; i++) {
            const a = Math.random() * TAU;
            const rr = Math.sqrt(Math.random()) * rad;
            const x = cx + Math.cos(a) * rr;
            const z = cz + Math.sin(a) * rr * 0.8;
            const ddx = x - 0.3;
            const ddz = z - 0.2;
            if (Math.hypot(ddx, ddz) < 1.9) continue;
            let len = lenMin + Math.random() * (lenMax - lenMin);
            if (ddz > -0.8 && Math.abs(ddx) < 2.4) len = Math.min(len, WATER_Y - 0.06 - BED_Y);
            const halfW = kind === 0 ? 0.06 + Math.random() * 0.05 : kind === 1 ? 0.018 + Math.random() * 0.014 : 0.2 + Math.random() * 0.14;
            const lean = (Math.random() - 0.5) * 0.5;
            const curl = (Math.random() - 0.5) * 0.3;
            const amp = (kind === 0 ? 0.5 : kind === 1 ? 0.34 : 0.24) * (0.7 + len * 0.16);
            const tone = kind === 0 ? 0.15 + Math.random() * 0.35 : kind === 1 ? 0.55 + Math.random() * 0.4 : 0.05 + Math.random() * 0.3;
            const blade = addBlade(x, z, len, halfW, Math.random() * TAU, lean, curl, kind === 2 ? 7 : 9, Math.random() * TAU, tone, amp, kind);
            const top = blade.centers[blade.centers.length - 1];
            if (top[1] > WATER_Y + 0.12 && !(ddz > -0.8 && Math.abs(ddx) < 2.4)) perchBlades.push(blade);
        }
    });

    const shallows = [
        [-2.25, 2.96, 1.23, 0.98, 2.2], [2.28, 2.88, 1.26, 1.02, 3.7],
        [-2.14, 0.04, 0.89, 0.79, 4.2], [2.3, -0.18, 0.91, 0.79, 5.7],
        [-4.2, 1.75, 2.25, 1.30, 0.8], [4.4, 1.22, 2.30, 1.24, 2.3],
        [-4.25, -1.12, 1.45, 0.77, 4.8], [3.9, -1.7, 1.38, 0.89, 3.2],
        [-2.84, -3.53, 1.20, 0.75, 2.4], [2.5, -3.93, 1.18, 0.75, 1.2],
        [-5.1, -5.4, 1.96, 0.92, 1.7], [5.24, -5.13, 1.94, 1.03, 0.6],
        [-7.3, -7.6, 3.9, 2.2, 7.1], [7.5, -9.3, 4.0, 2.8, 3.2],
        [-4.8, -12.0, 3.6, 2.0, 1.4], [3.9, -14.4, 3.7, 2.6, 5.2],
        [-8.6, -18.0, 4.6, 2.3, 6.0], [6.3, -20.0, 5.0, 2.9, 2.2]
    ];
    const bankMaterial = flat('#ffffff', { vertexColors: true, side: THREE.DoubleSide });
    const bankDark = new THREE.Color('#0c211e');
    const bankMoss = new THREE.Color('#33574a');
    const bankColor = new THREE.Color();
    const bankPositions = [];
    const bankColors = [];
    const bankIndices = [];
    const bankSteps = 32;
    function bankRadius(angle, seed) {
        return 1 + 0.15 * Math.sin(angle * 3 + seed) + 0.095 * Math.cos(angle * 7 - seed * 1.5);
    }

    shallows.forEach(([cx, cz, width, depth, seed]) => {
        const base = bankPositions.length / 3;
        for (let ring = 0; ring <= 4; ring++) {
            const r = ring / 4;
            for (let j = 0; j <= bankSteps; j++) {
                const a = j / bankSteps * TAU;
                const extent = r * bankRadius(a, seed);
                const y = WATER_Y + 0.12 - Math.pow(r, 2) * 0.18 + Math.sin(a * 9 + seed) * r * 0.015;
                bankPositions.push(cx + Math.cos(a) * extent * width, y, cz + Math.sin(a) * extent * depth);
                const moss = (1 - r * 0.78) * (0.45 + 0.47 * Math.pow(Math.sin(j * 1.93 + ring * 3 + seed), 2));
                bankColor.copy(bankDark).lerp(bankMoss, moss).toArray(bankColors, bankColors.length);
                if (ring < 4 && j < bankSteps) {
                    const v = base + ring * (bankSteps + 1) + j;
                    bankIndices.push(v, v + 1, v + bankSteps + 1, v + 1, v + bankSteps + 2, v + bankSteps + 1);
                }
            }
        }
        const tufts = depth > 2 ? (lowPower ? 32 : 65) : (lowPower ? 55 : 98);
        for (let j = 0; j < tufts; j++) {
            const angle = Math.random() * TAU;
            const r = 0.23 + Math.sqrt(Math.random()) * 0.69;
            const extent = r * bankRadius(angle, seed);
            const x = cx + Math.cos(angle) * extent * width;
            const z = cz + Math.sin(angle) * extent * depth;
            const rootY = WATER_Y + 0.108 - r * r * 0.17;
            const height = (0.15 + Math.random() ** 1.5 * 0.70) * (0.55 + r * 0.48);
            const kind = j % 7 === 0 ? 2 : j % 3 === 0 ? 0 : 1;
            const leafWidth = kind === 2 ? 0.052 : 0.016 + Math.random() * 0.016;
            addBlade(x, z, height, leafWidth, angle, 0.22 + Math.random() * 0.38, Math.random() * 0.22,
                lowPower ? 4 : 5, Math.random() * TAU, 0.3 + Math.random() * 0.58, 0.14, kind, rootY);
        }
    });
    const bankGeo = new THREE.BufferGeometry();
    bankGeo.setAttribute('position', new THREE.Float32BufferAttribute(bankPositions, 3));
    bankGeo.setAttribute('color', new THREE.Float32BufferAttribute(bankColors, 3));
    bankGeo.setIndex(bankIndices);
    core.add(new THREE.Mesh(bankGeo, bankMaterial));

    const floatClusters = [
        [-4.9, -1.9, 0.8, 5], [5.1, -2.2, 0.8, 5], [-1.7, -2.5, 0.7, 4], [1.5, -2.7, 0.7, 4],
        [-3.4, 1.2, 0.8, 4], [3.6, 1.4, 0.8, 4], [-0.4, 2.2, 0.6, 3], [-5.4, 0.6, 0.7, 3], [5.6, 0.4, 0.7, 3]
    ];
    floatClusters.forEach(([cx, cz, rad, count]) => {
        const n = Math.max(2, Math.round(count * plantDensity));
        for (let i = 0; i < n; i++) {
            const a = Math.random() * TAU;
            const rr = Math.sqrt(Math.random()) * rad;
            const r = 0.16 + Math.random() * 0.24;
            addDisc(cx + Math.cos(a) * rr, WATER_Y + 0.014 + Math.random() * 0.008, cz + Math.sin(a) * rr, r, 12, 0.3 + Math.random() * 0.4, Math.random() * TAU);
        }
    });

    const weedClusters = [
        [-4.4, -2.8, 1.1], [4.6, -2.6, 1.1], [-2.2, -4.4, 1.0], [2.4, -4.2, 1.0], [-5.6, -1.4, 0.9],
        [5.7, -1.2, 0.9], [-3.8, 0.9, 0.9], [4.0, 1.1, 0.9], [-1.4, 1.8, 0.8], [1.6, 2.0, 0.8], [0.2, -3.2, 0.9]
    ];
    const weedPerCluster = lowPower ? 13 : 25;
    weedClusters.forEach(([cx, cz, rad]) => {
        for (let i = 0; i < weedPerCluster; i++) {
            const a = Math.random() * TAU;
            const rr = Math.pow(Math.random(), 0.7) * rad;
            const r = 0.028 + Math.random() * 0.045;
            addDisc(cx + Math.cos(a) * rr, WATER_Y + 0.02 + Math.random() * 0.006, cz + Math.sin(a) * rr, r, 6, 0.45 + Math.random() * 0.5, Math.random() * TAU);
        }
    });

    const plantGeo = new THREE.BufferGeometry();
    plantGeo.setAttribute('position', new THREE.Float32BufferAttribute(pPos, 3));
    plantGeo.setAttribute('aRoot', new THREE.Float32BufferAttribute(pRoot, 3));
    plantGeo.setAttribute('aParam', new THREE.Float32BufferAttribute(pParam, 4));
    plantGeo.setAttribute('aRidge', new THREE.Float32BufferAttribute(pRidge, 1));
    plantGeo.setIndex(pIndex);
    const plants = new THREE.Mesh(plantGeo, plantMat);
    plants.frustumCulled = false;
    core.add(plants);
    const updateMarshBanks = createMarshBanks(c, core, WATER_Y, waterUniforms.uTime);

    const stoneMatA = flat('#05171a');
    const stoneMatB = flat('#08201c');
    const mossMat = flat('#0c2a20');
    const stones = [
        [-5.6, -1.02, -1.6, 0.95, 0.34, 0.7], [5.8, -1.04, -2.0, 0.85, 0.3, 0.66], [-4.3, -1.0, 2.1, 0.6, 0.22, 0.5],
        [4.5, -1.0, 2.2, 0.66, 0.24, 0.52], [-1.6, -1.06, -5.0, 0.9, 0.3, 0.7], [2.2, -1.06, -5.2, 1.0, 0.32, 0.74]
    ];
    stones.forEach(([x, y, z, rx, ry, rz], i) => {
        blob(core, x, y, z, rx, ry, rz, i % 2 ? stoneMatA : stoneMatB, 12);
        blob(core, x + rx * 0.12, y + ry * 0.62, z - rz * 0.1, rx * 0.72, ry * 0.6, rz * 0.7, mossMat, 10);
    });

    for (let i = 0; i < 4; i++) {
        const m = flat('#05191c', { transparent: true, opacity: 0.5 });
        blob(core, -3.6 + i * 2.4, -0.84, 1.8 - i * 0.5, 1.7, 0.06, 0.8, m, 14);
    }

    const flies = makeFalling({
        count: lowPower ? 82 : 182, yMin: -0.7, ySpan: 3.0, spreadX: 14, centerX: 0.2,
        zMin: -26, zSpan: 20, colors: ['#f4ffba', '#ffeab5', '#cdf3a9'], size: 4.1, opacity: 0.85,
        speedMin: 0.08, speedMax: 0.3, swayX: 0.42, swayZ: 0.22, flicker: 1, fall: -1
    });
    core.add(flies.points);
    const fliesNear = makeFalling({
        count: lowPower ? 14 : 25, yMin: -0.8, ySpan: 2.2, spreadX: 1.2, centerX: 0.3,
        zMin: -0.6, zSpan: 1.4, colors: ['#ffffff', '#fff6d8'], size: 3.4, opacity: 0.9,
        speedMin: 0.16, speedMax: 0.5, swayX: 0.34, swayZ: 0.2, flicker: 1, fall: -1
    });
    core.add(fliesNear.points);

    const flyCount = lowPower ? 135 : 310;
    const flyPos = new Float32Array(flyCount * 3);
    const flyBright = new Float32Array(flyCount);
    const flySize = new Float32Array(flyCount);
    const reflPos = new Float32Array(flyCount * 3);
    const reflBright = new Float32Array(flyCount);
    const flyData = [];
    const perchedLotus = lowPower ? 10 : 18;
    const perchedGrass = lowPower ? 13 : 28;
    for (let i = 0; i < flyCount; i++) {
        const f = {
            hx: 0, hy: 0, hz: 0,
            ax: 0.5 + Math.random() * 0.7, ay: 0.1 + Math.random() * 0.16, az: 0.4 + Math.random() * 0.6,
            w1: 0.16 + Math.random() * 0.22, w2: 0.5 + Math.random() * 0.5, w3: 0.14 + Math.random() * 0.2,
            p1: Math.random() * TAU, p2: Math.random() * TAU, p3: Math.random() * TAU,
            blink: 1.4 + Math.random() * 2.6, bp: Math.random() * TAU, gate: 0.15 + Math.random() * 0.12, gp: Math.random() * TAU,
            size: 0.7 + Math.random() * 0.75,
            sx: 0, sy: 0, sz: 0, sk: 0.8 + Math.random() * 1.5,
            perch: null
        };
        if (i < perchedLotus) {
            const node = petalNodes[Math.floor(Math.random() * petalNodes.length)];
            f.perch = { type: 'petal', node, s: node.length * (0.45 + Math.random() * 0.45), side: (Math.random() - 0.5) * 0.2 };
        } else if (i < perchedLotus + perchedGrass && perchBlades.length) {
            const blade = perchBlades[Math.floor(Math.random() * perchBlades.length)];
            const ci = blade.centers.length - 1 - Math.floor(Math.random() * 3);
            f.perch = { type: 'blade', blade, ci };
        } else {
            const [bankX, bankZ, bankWidth, bankDepth] = shallows[(i * 7) % shallows.length];
            let x = 0;
            let z = 0;
            const near = i % 5 === 0;
            const nearBank = i % 5 < 4;
            for (let tries = 0; tries < 12; tries++) {
                if (near) {
                    const a = Math.random() * TAU;
                    const r = 1.5 + Math.random() * 1.8;
                    x = 0.3 + Math.cos(a) * r;
                    z = 0.2 + Math.sin(a) * r * 0.9;
                } else if (nearBank) {
                    x = bankX + (Math.random() - 0.5) * bankWidth * 2.45;
                    z = bankZ + (Math.random() - 0.5) * bankDepth * 2.25;
                } else {
                    x = (Math.random() * 2 - 1) * 14.5;
                    z = -26.3 + Math.random() * 32.0;
                }
                if (!(Math.abs(x - 0.3) < 1.7 && z > 0.3)) break;
            }
            f.hx = x;
            f.hz = z;
            f.hy = WATER_Y + 0.18 + Math.pow(Math.random(), nearBank ? 2.25 : 1.22) * (nearBank ? 1.95 : 3.3);
        }
        const ddx = f.hx - 0.3;
        const ddz = f.hz - 0.2;
        const dl = Math.hypot(ddx, ddz) || 1;
        f.sx = ddx / dl;
        f.sz = ddz / dl;
        f.sy = 0.5 + Math.random() * 0.9;
        flySize[i] = f.size;
        flyData.push(f);
    }

    const flyGeo = new THREE.BufferGeometry();
    flyGeo.setAttribute('position', new THREE.BufferAttribute(flyPos, 3).setUsage(THREE.DynamicDrawUsage));
    flyGeo.setAttribute('aBright', new THREE.BufferAttribute(flyBright, 1).setUsage(THREE.DynamicDrawUsage));
    flyGeo.setAttribute('aSize', new THREE.BufferAttribute(flySize, 1));
    const reflGeo = new THREE.BufferGeometry();
    reflGeo.setAttribute('position', new THREE.BufferAttribute(reflPos, 3).setUsage(THREE.DynamicDrawUsage));
    reflGeo.setAttribute('aBright', new THREE.BufferAttribute(reflBright, 1).setUsage(THREE.DynamicDrawUsage));
    reflGeo.setAttribute('aSize', new THREE.BufferAttribute(flySize, 1));

    function makeFlyMaterial(uSize, mirror) {
        return new THREE.ShaderMaterial({
            transparent: true,
            depthWrite: false,
            blending: mirror ? THREE.AdditiveBlending : THREE.NormalBlending,
            fog: false,
            toneMapped: false,
            uniforms: { uSize: { value: uSize }, uMirror: { value: mirror }, uTime: { value: 0 } },
            vertexShader: `
                uniform float uSize;
                attribute float aBright;
                attribute float aSize;
                varying float vBright;
                varying float vSeed;
                void main() {
                    vec4 mv = modelViewMatrix * vec4(position, 1.0);
                    gl_Position = projectionMatrix * mv;
                    gl_PointSize = aSize * uSize * (12.0 / max(1.0, -mv.z));
                    vBright = aBright;
                    vSeed = fract(aSize * 21.43);
                }
            `,
            fragmentShader: `
                uniform float uMirror;
                uniform float uTime;
                varying float vBright;
                varying float vSeed;

                float oval(vec2 p, vec2 center, vec2 radius) {
                    return 1.0 - smoothstep(0.68, 1.0, length((p - center) / radius));
                }

                void main() {
                    vec2 c = gl_PointCoord - vec2(0.5);
                    float yaw = vSeed * 6.283 + sin(uTime * 1.15 + vSeed * 15.0) * 0.52;
                    vec2 p = mat2(cos(yaw), -sin(yaw), sin(yaw), cos(yaw)) * c;
                    float spread = 0.43 + 0.57 * abs(sin(uTime * 44.0 + vSeed * 27.0));
                    vec2 wing = vec2(abs(p.x) / spread, p.y);
                    wing.y -= wing.x * 0.62;
                    float wings = oval(wing, vec2(0.13, -0.09), vec2(0.17, 0.075));
                    float shell = oval(p, vec2(0.0, -0.04), vec2(0.086, 0.24));
                    float head = oval(p, vec2(0.0, -0.22), vec2(0.071, 0.065));
                    float abdomen = oval(p, vec2(0.0, 0.115), vec2(0.083, 0.108));
                    float plates = 0.72 + 0.28 * smoothstep(-0.5, 0.5, cos(p.y * 108.0));
                    float light = clamp(vBright, 0.0, 1.0);
                    vec2 glowOffset = p - vec2(0.0, 0.11);
                    float glowDistance = dot(glowOffset, glowOffset);
                    float haze = exp(-glowDistance * 31.0) * light;
                    float glimmer = exp(-glowDistance * 132.0) * light;
                    vec3 color = vec3(0.30, 0.49, 0.13);
                    color = mix(color, vec3(0.25, 0.33, 0.19), wings * 0.75);
                    color = mix(color, vec3(0.06, 0.088, 0.04), max(shell, head));
                    vec3 luminous = mix(vec3(0.72, 0.95, 0.32), vec3(1.0, 0.78, 0.27), smoothstep(0.23, 0.88, vSeed));
                    color = mix(color, luminous * plates, max(abdomen * light, haze * 0.78));
                    color += vec3(0.43, 0.33, 0.14) * glimmer;
                    float alpha = max(max(shell, head) * (0.32 + light * 0.46), max(wings * 0.37, haze * 0.58 + glimmer * 0.52));
                    float reflection = oval(c, vec2(0.0), vec2(0.38, 0.19)) * light * 0.62;
                    gl_FragColor = vec4(mix(color, vec3(0.60, 0.84, 0.27), uMirror), mix(alpha, reflection, uMirror));
                    #include <colorspace_fragment>
                }
            `
        });
    }
    const reflPoints = new THREE.Points(reflGeo, makeFlyMaterial(46, 1));
    reflPoints.frustumCulled = false;
    reflPoints.renderOrder = 1;
    core.add(reflPoints);
    const flyPoints = new THREE.Points(flyGeo, makeFlyMaterial(34, 0));
    flyPoints.frustumCulled = false;
    flyPoints.renderOrder = 2;
    core.add(flyPoints);

    const lightIdx = [];
    for (let k = 0; k < 8; k++) lightIdx.push(Math.floor(((k + 0.5) / 8) * flyCount));

    const washTex = makeTexture(1280, 800, (c2, w, h) => {
        c2.clearRect(0, 0, w, h);
        vignetteAlpha(c2, w, h, 1.35, 0.85);
        const blobAt = (x, y, r, color, alpha) => {
            const g = c2.createRadialGradient(x, y, 0, x, y, r);
            g.addColorStop(0, `rgba(${color},${alpha})`);
            g.addColorStop(0.55, `rgba(${color},${alpha * 0.55})`);
            g.addColorStop(1, `rgba(${color},0)`);
            c2.fillStyle = g;
            c2.fillRect(x - r, y - r, r * 2, r * 2);
        };
        blobAt(w * 0.16, h * 0.2, w * 0.3, '44,28,62', 0.5);
        blobAt(w * 0.82, h * 0.26, w * 0.26, '36,30,70', 0.42);
        blobAt(w * 0.5, h * 0.78, w * 0.34, '22,74,74', 0.34);
        blobAt(w * 0.9, h * 0.78, w * 0.22, '30,86,78', 0.3);
        blobAt(w * 0.08, h * 0.7, w * 0.2, '20,58,56', 0.3);
        blobAt(w * 0.55, h * 0.3, w * 0.24, '120,160,150', 0.1);
        const bottom = c2.createLinearGradient(0, h * 0.6, 0, h);
        bottom.addColorStop(0, 'rgba(4,14,18,0)');
        bottom.addColorStop(1, 'rgba(4,12,16,0.86)');
        c2.fillStyle = bottom;
        c2.fillRect(0, h * 0.6, w, h * 0.4);
        for (let i = 0; i < 2600; i++) {
            c2.fillStyle = `rgba(190,230,220,${0.03 + Math.random() * 0.05})`;
            c2.fillRect(Math.random() * w, Math.random() * h, 1 + Math.random() * 2, 1);
        }
    });
    core.add(screenLayer(washTex, { opacity: 0.95, order: 68 }));

    const look = {
        bg: 0x151b31, fog: 0x293945, fogDensity: 0.012,
        hemiSky: 0x2f6a60, hemiGround: 0x091618, hemiIntensity: 0.6,
        moonColor: 0xcfeae0, moonIntensity: 0.6,
        fillColor: 0x8fe0d0, fillIntensity: 0.35,
        exposure: 1.0
    };

    let enterE = 1;
    let openPulse = 0;
    let leafWobble = 0;
    let startle = 0;
    let time = 0;

    function activate() {
        openPulse = 0;
        leafWobble = 0;
        startle = 0;
        waterUniforms.uRipple.value.z = -100;
        flies.uniforms.uBoost.value = 1;
        fliesNear.uniforms.uBoost.value = 1;
    }

    function enter(p) { enterE = p; }
    function triggerLotus() {
        openPulse = 1;
        startle = 1;
        flies.uniforms.uBoost.value = 2.6;
        fliesNear.uniforms.uBoost.value = 2.6;
    }
    const ripplePoint = new THREE.Vector3();
    function triggerWater() {
        const point = core.localToWorld(ripplePoint.set(0.3 + (Math.random() - 0.5) * 3.8, WATER_Y, -1 + Math.random() * 3.2));
        waterUniforms.uRipple.value.set(point.x, point.z, time);
    }
    function triggerLeaf() { leafWobble = 1; }


    function bladePoint(blade, ci, out, o) {
        const c = blade.centers[ci];
        const k = c[3] * c[3];
        const ph = blade.phase;
        const w1 = Math.sin(time * 0.52 + ph + blade.rootX * 0.7);
        const w2 = Math.sin(time * 0.9 + ph * 1.7 + blade.rootZ * 0.5);
        const w3 = Math.cos(time * 0.37 + ph * 0.6);
        const ru = leafWobble * Math.sin(time * 5.0 + ph * 3.0) * 0.35;
        out[o] = c[0] + (w1 * 0.55 + w2 * 0.22 + ru) * blade.amp * k;
        out[o + 1] = c[1] - (Math.abs(w1) * 0.5 + Math.abs(ru)) * blade.amp * k * 0.25;
        out[o + 2] = c[2] + (w3 * 0.4 + w2 * 0.15) * blade.amp * k;
    }

    function updateFlies(t, ent) {
        const s = startle;
        const fade = 0.3 + 0.7 * ent;
        for (let i = 0; i < flyCount; i++) {
            const f = flyData[i];
            let x;
            let y;
            let z;
            if (f.perch && f.perch.type === 'petal') {
                const n = f.perch.node;
                const tilt = n.petal.rotation.x;
                const az = n.pivot.rotation.y + lotus.rotation.y;
                const sr = f.perch.s;
                const rad = sr * Math.sin(tilt) + 0.02;
                const sc = lotus.scale.x;
                x = lotus.position.x + (Math.sin(az) * rad + Math.cos(az) * f.perch.side) * sc;
                y = lotus.position.y + (sr * Math.cos(tilt) - n.length * 0.1) * sc + 0.04;
                z = lotus.position.z + (Math.cos(az) * rad - Math.sin(az) * f.perch.side) * sc;
            } else if (f.perch && f.perch.type === 'blade') {
                bladePoint(f.perch.blade, f.perch.ci, flyPos, i * 3);
                x = flyPos[i * 3];
                y = flyPos[i * 3 + 1] + 0.05;
                z = flyPos[i * 3 + 2];
            } else {
                x = f.hx + Math.sin(t * f.w1 + f.p1) * f.ax + Math.sin(t * f.w1 * 2.6 + f.p2) * f.ax * 0.3;
                y = f.hy + Math.sin(t * f.w2 + f.p2) * f.ay;
                z = f.hz + Math.cos(t * f.w3 + f.p3) * f.az + Math.cos(t * f.w3 * 2.3 + f.p1) * f.az * 0.3;
            }
            x += f.sx * s * f.sk;
            y += f.sy * s * f.sk + Math.sin(t * 9 + f.p1) * 0.05 * s;
            z += f.sz * s * f.sk;
            if (y < WATER_Y + 0.06) y = WATER_Y + 0.06;
            flyPos[i * 3] = x;
            flyPos[i * 3 + 1] = y;
            flyPos[i * 3 + 2] = z;

            const pulse = Math.pow(0.5 + 0.5 * Math.sin(t * f.blink + f.bp), 5);
            const gate = 0.6 + 0.4 * Math.sin(t * f.gate + f.gp);
            const h = y - WATER_Y;
            const nearWater = 1 - Math.min(1, Math.max(0, h / 1.1));
            let b = (0.17 + 0.83 * pulse * gate) * (1 + 0.85 * nearWater) + s * 0.9;
            if (f.perch) b = b * 0.85 + 0.1;
            b *= fade;
            flyBright[i] = b;

            reflPos[i * 3] = x + Math.sin(t * 1.3 + f.p1) * 0.04;
            reflPos[i * 3 + 1] = WATER_Y * 2 - y;
            reflPos[i * 3 + 2] = z + Math.cos(t * 1.1 + f.p2) * 0.04;
            reflBright[i] = b * 0.3 * (0.4 + 0.6 * nearWater);
        }
        flyGeo.attributes.position.needsUpdate = true;
        flyGeo.attributes.aBright.needsUpdate = true;
        reflGeo.attributes.position.needsUpdate = true;
        reflGeo.attributes.aBright.needsUpdate = true;
        for (let k = 0; k < 8; k++) {
            const i = lightIdx[k];
            plantUniforms.uFly.value[k].set(flyPos[i * 3], flyPos[i * 3 + 1], flyPos[i * 3 + 2], flyBright[i] * 0.5);
        }
    }

    function update(dt, t) {
        time = t;
        const ent = easeOut(enterE);
        backdrop.uniforms.uTime.value = t;
        waterUniforms.uTime.value = t;
        flies.uniforms.uTime.value = t;
        fliesNear.uniforms.uTime.value = t;
        openPulse *= Math.exp(-dt * 1.5);
        leafWobble *= Math.exp(-dt * 1.6);
        startle *= Math.exp(-dt * 0.85);
        waterUniforms.uGlow.value = 0.35 + openPulse * 0.5;
        plantUniforms.uTime.value = t;
        plantUniforms.uRustle.value = leafWobble;
        plantUniforms.uLotusGlow.value = 0.35 + openPulse * 0.65 + startle * 0.5;

        const open = openPulse * 0.55 + 0.06 * Math.sin(t * 0.7);
        petalNodes.forEach((n) => {
            const breathe = Math.sin(t * 0.9 + n.phase) * 0.06;
            n.petal.rotation.x = n.tilt * (0.9 + open * 1.1) + breathe + open * 0.24;
            n.petal.rotation.z = Math.sin(t * 0.6 + n.phase * 0.7) * 0.02;
        });
        lotus.rotation.y = Math.sin(t * 0.22) * 0.05;
        lotus.position.y = -0.3 + Math.sin(t * 0.5) * 0.035 + openPulse * 0.08;
        lotus.scale.setScalar((0.6 + 0.4 * ent) * (1 + openPulse * 0.08));

        const flare = 0.55 + openPulse * 0.75 + Math.sin(t * 1.6) * 0.05;
        coreGlow.material.opacity = (0.28 * flare + 0.075) * (0.4 + 0.6 * ent);
        coreGlow.scale.setScalar(1.1 + openPulse * 0.7);
        coreGlow2.material.opacity = (0.12 + openPulse * 0.16) * (0.4 + 0.6 * ent);
        coreGlow2.scale.setScalar(2.6 + openPulse * 1.0);
        coreGlow3.material.opacity = (0.07 + openPulse * 0.08) * (0.4 + 0.6 * ent);
        coreGlowTop.material.opacity = (0.09 + openPulse * 0.18 + Math.sin(t * 1.3) * 0.02) * (0.4 + 0.6 * ent);
        coreGlowTop.scale.setScalar(1.9 + openPulse * 0.9);
        coreGlowRim.material.opacity = (0.09 + openPulse * 0.14) * (0.4 + 0.6 * ent);
        coreGlowRim.scale.setScalar(3.0 + openPulse * 1.2);
        lotusUnder.material.opacity = (0.16 + openPulse * 0.18) * (0.4 + 0.6 * ent);
        lotusCoreMat.emissiveIntensity = 0.3 + openPulse * 0.24;

        buds.forEach(({ blossom, y }, i) => {
            blossom.rotation.y = Math.sin(t * 0.3 + i * 1.6) * 0.12;
            blossom.position.y = y + Math.sin(t * 0.45 + i * 1.2) * 0.035;
        });
        marshLotuses.update(t, leafWobble + openPulse * 0.55);
        updateMarshBanks(t, leafWobble);

        pads.forEach((p, i) => {
            p.pad.rotation.z = p.rot + Math.sin(t * 0.35 + p.phase) * 0.05 + leafWobble * Math.sin(t * 6 + i) * 0.1;
            p.pad.position.y = WATER_Y + 0.032 + Math.sin(t * 0.4 + p.phase) * 0.009;
        });

        updateFlies(t, ent);
        flyPoints.material.uniforms.uTime.value = t;

        flies.uniforms.uBoost.value = lerp(flies.uniforms.uBoost.value, 1 + openPulse * 1.4, 0.2);
        fliesNear.uniforms.uBoost.value = flies.uniforms.uBoost.value;
        flies.uniforms.uOpacity.value = (0.18 + 0.28 * ent) * (1 + openPulse * 0.35);
        fliesNear.uniforms.uOpacity.value = (0.10 + 0.12 * ent) * (1 + openPulse * 0.5);
    }

    return {
        group: g0, look, update, activate, enter, actions: [triggerLotus, triggerWater, triggerLeaf],
        sky: { zenith: '#181831', horizon: '#766267' },
        mist: { flash: 0.8, flashWidth: 0.34, tintMix: 0.5, spark: 1.0 },
        dive: { depth: 1.2, drop: 0.12, side: 0, roll: 0 },
        distWide: 1.0, distNarrow: 1.18, targetWide: 1.45, targetNarrow: 1.58
    };
}
