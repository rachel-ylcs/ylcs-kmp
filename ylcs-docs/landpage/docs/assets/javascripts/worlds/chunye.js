import { createChunyeBird } from './chunye-bird.js';

export function createChunyeWorld(c) {
    const { kit, THREE, lowPower, makeTexture, TAU, easeOut, flat, add, group, blob, curve2, strip, petalGeometry, screenLayer, vignetteAlpha, makeBackdrop, glow } = c;
    const g0 = new THREE.Group();
    g0.position.set(0, 1.95, 0);
    const core = group(g0, -0.42, -0.28, 0);
    core.scale.setScalar(1.28);
    const windUniforms = { uTime: { value: 0 }, uGust: { value: 0 } };

    const backdrop = makeBackdrop({
        top: '#fbd9e2', mid: '#f7bccd', bottom: '#f0a2ba', accent: '#ffffff',
        seed: 6.2, cloud: 0.5, vignette: 0.22, horizonY: 0.08
    });
    g0.add(backdrop.mesh);

    const paperTex = makeTexture(1280, 800, (c, w, h) => {
        c.clearRect(0, 0, w, h);
        c.globalCompositeOperation = 'lighter';
        for (let i = 0; i < 16; i++) {
            const x = Math.random() * w;
            const y = Math.random() * h;
            const r = 90 + Math.random() * 210;
            const g = c.createRadialGradient(x, y, 0, x, y, r);
            g.addColorStop(0, 'rgba(255,255,255,0.12)');
            g.addColorStop(1, 'rgba(255,255,255,0)');
            c.fillStyle = g;
            c.fillRect(x - r, y - r, r * 2, r * 2);
        }
        c.globalCompositeOperation = 'source-over';
        for (let i = 0; i < 6000; i++) {
            c.fillStyle = Math.random() > 0.5 ? 'rgba(255,255,255,0.09)' : 'rgba(190,120,140,0.05)';
            c.fillRect(Math.random() * w, Math.random() * h, 1 + Math.random() * 2, 1);
        }

        c.globalCompositeOperation = 'source-over';
        for (let i = 0; i < 90; i++) {
            c.strokeStyle = `rgba(140,180,120,${0.05 + Math.random() * 0.1})`;
            c.lineWidth = 2 + Math.random() * 5;
            const x = Math.random() * w;
            const y = h * (0.74 + Math.random() * 0.24);
            c.beginPath();
            c.moveTo(x, y);
            c.quadraticCurveTo(x + 40, y - 30 - Math.random() * 40, x + 90 + Math.random() * 60, y - 40);
            c.stroke();
        }
        vignetteAlpha(c, w, h, 0.5, 0.5);
    });
    core.add(screenLayer(paperTex, { opacity: 0.95, order: 68 }));

    const MEADOW = { x: 1.9, y: -2.86, z: -1.55, rx: 5.4, rz: 5.0 };
    const FIELD = { left: -22, right: 23, back: -22, front: 14 };

    function meadowR(x, z) {
        return Math.hypot((x - MEADOW.x) / MEADOW.rx, (z - MEADOW.z) / MEADOW.rz);
    }

    function meadowHeight(x, z) {
        const r = Math.min(1, meadowR(x, z));
        const dome = 0.5 * (1 - r * r * (3 - 2 * r));
        const roll = Math.sin(x * 0.55 + 1.3) * Math.cos(z * 0.48 - 0.6) * 0.14 + Math.sin(x * 1.7 - z * 1.2) * 0.05;
        const leftBank = 0.92 * (1 - THREE.MathUtils.smoothstep(x, -6.2, -0.8));
        const distantSlope = 0.16 * Math.max(0, -z - 3.2);
        const foreground = 0.23 * THREE.MathUtils.smoothstep(z, 2.4, 7.4);
        return MEADOW.y + dome + roll * (1 - r * 0.5) - leftBank - distantSlope + foreground;
    }

    const groundGeo = new THREE.PlaneGeometry(FIELD.right - FIELD.left, FIELD.front - FIELD.back, 128, 108);
    groundGeo.rotateX(-Math.PI / 2);
    groundGeo.translate((FIELD.right + FIELD.left) * 0.5, 0, (FIELD.front + FIELD.back) * 0.5);
    const groundPos = groundGeo.attributes.position;
    for (let i = 0; i < groundPos.count; i++) {
        const x = groundPos.getX(i);
        const z = groundPos.getZ(i);
        groundPos.setY(i, meadowHeight(x, z));
    }

    const groundMat = new THREE.ShaderMaterial({
        transparent: true,
        depthWrite: true,
        side: THREE.DoubleSide,
        toneMapped: false,
        fog: false,
        uniforms: {
            uTime: windUniforms.uTime,
            uDeep: { value: new THREE.Color('#2f5a2a') },
            uMid: { value: new THREE.Color('#5b9642') },
            uLight: { value: new THREE.Color('#98c961') },
            uSun: { value: new THREE.Color('#e4ee9c') },
            uHaze: { value: new THREE.Color('#f4cad3') }
        },
        vertexShader: `
            varying vec3 vPos;
            void main() {
                vPos = position;
                gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
            }
        `,
        fragmentShader: `
            uniform float uTime;
            uniform vec3 uDeep;
            uniform vec3 uMid;
            uniform vec3 uLight;
            uniform vec3 uSun;
            uniform vec3 uHaze;
            varying vec3 vPos;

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
                vec2 p = vPos.xz;
                float n = fbm(p * 0.6 + vec2(3.1, 1.7));
                float n2 = fbm(p * 1.9 - vec2(1.4, 5.2));
                vec3 col = mix(uDeep, uMid, smoothstep(0.28, 0.7, n));
                col = mix(col, uLight, smoothstep(0.42, 0.86, n2) * 0.65);
                col *= 0.82 + 0.34 * fbm(p * 5.1);
                float sun = smoothstep(0.5, 0.9, fbm(p * 0.4 + vec2(11.0, 4.0) + vec2(uTime * 0.02, 0.0)));
                col = mix(col, uSun, sun * 0.36);
                col *= 0.95 + 0.07 * sin(uTime * 0.5 + p.x * 0.9 + p.y * 0.7);
                float distanceHaze = 1.0 - smoothstep(-19.0, -3.8, p.y + n * 1.2);
                col = mix(col, uHaze, distanceHaze * 0.87);
                float horizon = smoothstep(-22.0, -17.0, p.y + n * 0.8);
                if (horizon < 0.004) discard;
                gl_FragColor = vec4(col, horizon);
                #include <colorspace_fragment>
            }
        `
    });
    const ground = new THREE.Mesh(groundGeo, groundMat);
    ground.frustumCulled = false;
    ground.renderOrder = 4;
    core.add(ground);

    const bladeSeg = 4;
    const bladePos = [];
    const bladeUv = [];
    const bladeIdx = [];
    for (let i = 0; i <= bladeSeg; i++) {
        const t = i / bladeSeg;
        const hw = 0.5 * (1 - t * t * t) * (0.72 + 0.28 * Math.min(1, t * 3.2));
        const z = -0.18 * t * t;
        bladePos.push(-hw, t, z, hw, t, z);
        bladeUv.push(0, t, 1, t);
    }
    for (let i = 0; i < bladeSeg; i++) {
        const a = i * 2;
        bladeIdx.push(a, a + 1, a + 2, a + 1, a + 3, a + 2);
    }
    const bladeGeo = new THREE.BufferGeometry();
    bladeGeo.setAttribute('position', new THREE.Float32BufferAttribute(bladePos, 3));
    bladeGeo.setAttribute('uv', new THREE.Float32BufferAttribute(bladeUv, 2));
    bladeGeo.setIndex(bladeIdx);

    const bladeMat = new THREE.ShaderMaterial({
        side: THREE.DoubleSide,
        toneMapped: false,
        fog: false,
        uniforms: {
            uTime: windUniforms.uTime,
            uGust: windUniforms.uGust,
            uRoot: { value: new THREE.Color('#223a1c') },
            uTip: { value: new THREE.Color('#cee6a2') }
        },
        vertexShader: `
            uniform float uTime;
            uniform float uGust;
            attribute vec4 aRand;
            varying float vH;
            varying vec3 vTint;
            varying float vLean;
            void main() {
                vH = uv.y;
                vec3 root = (instanceMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
                float height = length(instanceMatrix[1].xyz);
                vec4 lp = instanceMatrix * vec4(position, 1.0);
                float ph = aRand.x * 6.2831;
                float gust = sin(uTime * 0.55 - root.x * 0.28 - root.z * 0.2 + aRand.w * 1.5) * 0.5 + 0.5;
                float sway = sin(uTime * 1.35 + root.x * 0.6 + root.z * 0.45 + ph * 0.4);
                float flutter = sin(uTime * 3.3 + ph * 4.0);
                float bend = (aRand.y - 0.3) * 0.44 + (0.1 + 0.26 * gust) * sway + flutter * 0.03 + uGust * (0.24 * sway + 0.12);
                float k = vH * vH;
                float ang = aRand.z * 6.2831;
                vec2 dir = normalize(vec2(cos(ang), sin(ang)) * 0.55 + vec2(1.0, 0.12));
                lp.x += dir.x * bend * k * height;
                lp.z += dir.y * bend * k * height;
                lp.y -= abs(bend) * 0.34 * k * height;
                vLean = bend;
                vTint = instanceColor;
                gl_Position = projectionMatrix * modelViewMatrix * lp;
            }
        `,
        fragmentShader: `
            uniform vec3 uRoot;
            uniform vec3 uTip;
            varying float vH;
            varying vec3 vTint;
            varying float vLean;
            void main() {
                float h = clamp(vH, 0.0, 1.0);
                vec3 col = mix(uRoot, uTip, pow(h, 0.8)) * vTint;
                col *= 0.74 + 0.5 * h;
                col += vec3(0.07, 0.09, 0.02) * smoothstep(0.5, 1.0, h) * (0.5 + 0.5 * clamp(vLean * 2.2, -1.0, 1.0));
                gl_FragColor = vec4(col, 1.0);
                #include <colorspace_fragment>
            }
        `
    });

    const bladeTarget = lowPower ? 5200 : 16000;
    const bladeRoots = [];
    let bladeGuard = 0;
    while (bladeRoots.length < bladeTarget && bladeGuard++ < bladeTarget * 8) {
        const a = Math.random() * TAU;
        const rr = Math.sqrt(Math.random());
        const x = MEADOW.x + Math.cos(a) * rr * MEADOW.rx;
        const z = MEADOW.z + Math.sin(a) * rr * MEADOW.rz;
        const r = meadowR(x, z);
        if (r > 0.985) continue;
        const near = (z - MEADOW.z) / MEADOW.rz;
        const keep = (1 - Math.pow(r, 3.4)) * (0.36 + 0.64 * (near * 0.5 + 0.5));
        if (Math.random() > keep) continue;
        bladeRoots.push({ x, y: meadowHeight(x, z), z, r, near });
    }
    // Keep the detailed hill scatter and continue the grass toward the frame edges.
    const edgeRoots = lowPower ? 2400 : 7950;
    for (let i = 0; i < edgeRoots; i++) {
        const x = -16 + Math.random() * 30;
        const z = -10.5 + Math.random() * 21;
        const r = meadowR(x, z);
        const coverage = THREE.MathUtils.smoothstep(r, 0.59, 1.1)
            * THREE.MathUtils.smoothstep(z, -10.5, -6.1);
        if (Math.random() > coverage) continue;
        const near = THREE.MathUtils.clamp((z - MEADOW.z) / MEADOW.rz, -1, 1);
        bladeRoots.push({ x, y: meadowHeight(x, z), z, r, near });
    }

    const d = new THREE.Object3D();
    d.rotation.order = 'ZYX';
    const blades = new THREE.InstancedMesh(bladeGeo, bladeMat, bladeRoots.length);
    blades.frustumCulled = false;
    const bladeRand = new Float32Array(bladeRoots.length * 4);
    const bladeTint = new THREE.Color();
    const bladePalette = ['#4f8a3a', '#63a044', '#7fb851', '#437a34', '#98c45c', '#6aa648', '#a9cf68'].map((v) => new THREE.Color(v));
    bladeRoots.forEach((b, i) => {
        const far = 1 - (b.near * 0.5 + 0.5);
        const nearK = b.near > 0.5 ? 1 - (b.near - 0.5) * 0.5 : 1;
        const distanceScale = THREE.MathUtils.lerp(0.62, 1, THREE.MathUtils.smoothstep(b.z, -8.5, -3));
        const h = (0.22 + Math.random() * 0.32) * (1 + far * 0.6) * nearK * distanceScale;
        const w = (0.031 + Math.random() * 0.025) * (1 + far * 0.55);
        d.position.set(b.x, b.y - 0.03, b.z);
        d.rotation.set(0, (Math.random() - 0.5) * 1.9, 0);
        d.scale.set(w, h, h);
        d.updateMatrix();
        blades.setMatrixAt(i, d.matrix);
        bladeTint.copy(bladePalette[(Math.random() * bladePalette.length) | 0]).multiplyScalar(0.8 + Math.random() * 0.4);
        blades.setColorAt(i, bladeTint);
        bladeRand[i * 4] = Math.random();
        bladeRand[i * 4 + 1] = Math.random();
        bladeRand[i * 4 + 2] = Math.random();
        bladeRand[i * 4 + 3] = Math.random();
    });
    bladeGeo.setAttribute('aRand', new THREE.InstancedBufferAttribute(bladeRand, 4));
    blades.instanceMatrix.needsUpdate = true;
    blades.instanceColor.needsUpdate = true;
    core.add(blades);

    function tintedPetal(len, wide, tip, c0, c1) {
        const geo = petalGeometry(len, wide, tip);
        const pos = geo.attributes.position;
        const colors = [];
        const ca = new THREE.Color(c0);
        const cb = new THREE.Color(c1);
        const tmp = new THREE.Color();
        for (let i = 0; i < pos.count; i++) {
            tmp.copy(ca).lerp(cb, Math.min(1, pos.getY(i) / (len * tip)));
            colors.push(tmp.r, tmp.g, tmp.b);
        }
        geo.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));
        return geo;
    }

    const swayMat = new THREE.ShaderMaterial({
        side: THREE.DoubleSide,
        vertexColors: true,
        toneMapped: false,
        fog: false,
        uniforms: { uTime: windUniforms.uTime, uGust: windUniforms.uGust },
        vertexShader: `
            uniform float uTime;
            uniform float uGust;
            attribute vec4 aRand;
            varying vec3 vCol;
            void main() {
                vec3 root = (instanceMatrix * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
                float ph = aRand.x * 6.2831;
                float gust = sin(uTime * 0.55 - root.x * 0.28 - root.z * 0.2 + aRand.w * 1.5) * 0.5 + 0.5;
                float sway = sin(uTime * 1.35 + root.x * 0.6 + root.z * 0.45 + ph * 0.4);
                vec4 lp = instanceMatrix * vec4(position, 1.0);
                float amt = aRand.y * 0.07 + (0.03 + 0.07 * gust) * sway + uGust * 0.09 * sway;
                lp.x += amt;
                lp.y -= abs(amt) * 0.22;
                vCol = color * instanceColor;
                gl_Position = projectionMatrix * modelViewMatrix * lp;
            }
        `,
        fragmentShader: `
            varying vec3 vCol;
            void main() {
                gl_FragColor = vec4(vCol, 1.0);
                #include <colorspace_fragment>
            }
        `
    });

    const wildTarget = lowPower ? 46 : 110;
    const wildGeo = tintedPetal(0.5, 0.25, 1, '#d9d9d9', '#ffffff');
    const wildCenterGeo = new THREE.SphereGeometry(0.05, 6, 5);
    wildCenterGeo.setAttribute('color', new THREE.BufferAttribute(new Float32Array(wildCenterGeo.attributes.position.count * 3).fill(1), 3));
    const wildPetals = new THREE.InstancedMesh(wildGeo, swayMat, wildTarget * 5);
    const wildCenters = new THREE.InstancedMesh(wildCenterGeo, swayMat, wildTarget);
    const wildRand = new Float32Array(wildTarget * 4);
    const wildPetalRand = new Float32Array(wildTarget * 5 * 4);
    const wildPalette = ['#ffffff', '#ffe9f1', '#fff3b8', '#f8c6da', '#ffffff', '#e9d6ff'].map((v) => new THREE.Color(v));
    const frame = new THREE.Object3D();
    const tmpM = new THREE.Matrix4();
    const tintC = new THREE.Color();
    for (let i = 0; i < wildTarget; i++) {
        const src = bladeRoots[(Math.random() * bladeRoots.length) | 0];
        const lift = 0.26 + Math.random() * 0.26;
        const scale = 0.2 + Math.random() * 0.16;
        frame.position.set(src.x + (Math.random() - 0.5) * 0.1, src.y + lift, src.z + (Math.random() - 0.5) * 0.1);
        frame.rotation.set(-0.5 + (Math.random() - 0.5) * 0.5, (Math.random() - 0.5) * 0.9, 0);
        frame.scale.setScalar(1);
        frame.updateMatrix();
        const rot = Math.random() * TAU;
        const base = wildPalette[i % wildPalette.length];
        for (let k = 0; k < 5; k++) {
            d.position.set(0, 0, 0);
            d.rotation.set(0.32, 0, rot + k * (TAU / 5));
            d.scale.setScalar(scale);
            d.updateMatrix();
            tmpM.multiplyMatrices(frame.matrix, d.matrix);
            wildPetals.setMatrixAt(i * 5 + k, tmpM);
            tintC.copy(base).multiplyScalar(0.86 + Math.random() * 0.2);
            wildPetals.setColorAt(i * 5 + k, tintC);
        }
        d.position.set(0, 0, 0.03 * scale);
        d.rotation.set(0, 0, 0);
        d.scale.setScalar(scale * 1.5);
        d.updateMatrix();
        tmpM.multiplyMatrices(frame.matrix, d.matrix);
        wildCenters.setMatrixAt(i, tmpM);
        wildCenters.setColorAt(i, tintC.set('#f4c64a'));
        wildRand[i * 4] = Math.random();
        wildRand[i * 4 + 1] = Math.random();
        wildRand[i * 4 + 2] = Math.random();
        wildRand[i * 4 + 3] = Math.random();
        for (let k = 0; k < 5; k++) {
            const o = (i * 5 + k) * 4;
            wildPetalRand[o] = wildRand[i * 4];
            wildPetalRand[o + 1] = wildRand[i * 4 + 1];
            wildPetalRand[o + 2] = wildRand[i * 4 + 2];
            wildPetalRand[o + 3] = wildRand[i * 4 + 3];
        }
    }
    wildGeo.setAttribute('aRand', new THREE.InstancedBufferAttribute(wildPetalRand, 4));
    wildCenterGeo.setAttribute('aRand', new THREE.InstancedBufferAttribute(wildRand, 4));
    wildPetals.frustumCulled = false;
    wildCenters.frustumCulled = false;
    wildPetals.instanceMatrix.needsUpdate = true;
    wildCenters.instanceMatrix.needsUpdate = true;
    core.add(wildPetals, wildCenters);

    const barkTex = makeTexture(64, 256, (c, w, h) => {
        c.fillStyle = '#5b3f35';
        c.fillRect(0, 0, w, h);
        for (let i = 0; i < 300; i++) {
            c.fillStyle = Math.random() > 0.45 ? 'rgba(26,16,12,0.5)' : 'rgba(158,118,98,0.32)';
            c.fillRect(Math.random() * w, Math.random() * h, 1 + Math.random() * 2.4, 8 + Math.random() * 30);
        }
        for (let i = 0; i < 16; i++) {
            c.fillStyle = 'rgba(20,12,9,0.55)';
            c.fillRect(Math.random() * w, Math.random() * h, 5 + Math.random() * 10, 2 + Math.random() * 3);
        }
    }, { wrap: true });
    const barkMat = flat('#ffffff', { map: barkTex, vertexColors: true, side: THREE.DoubleSide });
    const branchG = group(core, 0, 0, -0.2);

    function limb(pts, r0, r1, radial, seed) {
        const n = pts.length;
        const positions = [];
        const uvs = [];
        const colors = [];
        const index = [];
        const light = new THREE.Vector3(-0.4, 0.75, 0.52).normalize();
        const tan = new THREE.Vector3();
        const nor = new THREE.Vector3();
        const bin = new THREE.Vector3();
        const ref = new THREE.Vector3(0, 0, 1);
        const dir = new THREE.Vector3();
        let len = 0;
        for (let i = 0; i < n; i++) {
            const p = pts[i];
            const a = pts[Math.max(0, i - 1)];
            const b = pts[Math.min(n - 1, i + 1)];
            tan.set(b[0] - a[0], b[1] - a[1], b[2] - a[2]).normalize();
            nor.crossVectors(tan, ref).normalize();
            bin.crossVectors(tan, nor).normalize();
            const t = i / (n - 1);
            if (i > 0) len += Math.hypot(p[0] - pts[i - 1][0], p[1] - pts[i - 1][1], p[2] - pts[i - 1][2]);
            const rad = (r0 + (r1 - r0) * Math.pow(t, 0.85)) * (1 + 0.17 * Math.sin(t * 19 + seed) + 0.08 * Math.sin(t * 47 + seed * 2.3));
            for (let k = 0; k <= radial; k++) {
                const ang = (k / radial) * TAU;
                dir.set(0, 0, 0).addScaledVector(nor, Math.cos(ang)).addScaledVector(bin, Math.sin(ang));
                positions.push(p[0] + dir.x * rad, p[1] + dir.y * rad, p[2] + dir.z * rad);
                uvs.push((k / radial) * 2, len * 3.2);
                const sh = 0.46 + 0.54 * Math.max(0, dir.dot(light));
                colors.push(sh, sh, sh);
            }
        }
        for (let i = 0; i < n - 1; i++) {
            for (let k = 0; k < radial; k++) {
                const a0 = i * (radial + 1) + k;
                const c0 = a0 + radial + 1;
                index.push(a0, c0, a0 + 1, a0 + 1, c0, c0 + 1);
            }
        }
        const geo = new THREE.BufferGeometry();
        geo.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
        geo.setAttribute('uv', new THREE.Float32BufferAttribute(uvs, 2));
        geo.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));
        geo.setIndex(index);
        const mesh = new THREE.Mesh(geo, barkMat);
        mesh.frustumCulled = false;
        return mesh;
    }

    const flowerSpots = [];
    const leafSpots = [];

    function growBranch(ctrl, radius, depth, seed) {
        const segs = depth === 0 ? (ctrl.length - 1) * 8 : depth === 1 ? 14 : 8;
        const pts = curve2(ctrl, segs);
        const n = pts.length;
        branchG.add(limb(pts, radius, radius * (depth === 2 ? 0.06 : 0.18), depth === 0 ? 11 : 7, seed));
        if (depth < 2) {
            const step = depth === 0 ? 4 : 3;
            for (let i = Math.round(n * 0.16); i < n - 2; i += step) {
                const p = pts[i];
                if (depth === 0 && (p[0] < -6.8 || p[0] > 5.6 || p[1] > 4.7)) continue;
                const q = pts[i + 1];
                const tx = q[0] - p[0];
                const ty = q[1] - p[1];
                const base = Math.atan2(ty, tx);
                const side = (i + depth) % 2 ? 1 : -1;
                const ang = base + side * (0.5 + Math.random() * 0.55);
                const l = (depth === 0 ? 0.8 : 0.42) * (0.6 + Math.random() * 0.75);
                const mid = [p[0] + Math.cos(ang) * l * 0.5 + (Math.random() - 0.5) * 0.12, p[1] + Math.sin(ang) * l * 0.5 + 0.06, p[2] + 0.05];
                const tip = [p[0] + Math.cos(ang) * l, p[1] + Math.sin(ang) * l * 0.85 + 0.05, p[2] + (Math.random() - 0.35) * 0.2];
                growBranch([p, mid, tip], radius * 0.52, depth + 1, seed + i * 1.7);
            }
        }
        if (depth >= 1) {
            for (let i = 1; i < n; i++) {
                const p = pts[i];
                if (Math.random() < 0.62) {
                    flowerSpots.push({
                        x: p[0] + (Math.random() - 0.5) * 0.09,
                        y: p[1] + (Math.random() - 0.5) * 0.09,
                        z: p[2] + 0.05 + Math.random() * 0.07,
                        s: 0.15 + Math.random() * 0.1,
                        rot: Math.random() * TAU,
                        tilt: (Math.random() - 0.5) * 1.0,
                        yaw: (Math.random() - 0.5) * 0.8
                    });
                } else if (Math.random() < 0.45) {
                    leafSpots.push({ x: p[0], y: p[1], z: p[2] + 0.03, s: 0.2 + Math.random() * 0.14, rot: Math.random() * TAU });
                }
            }
        }
    }

    const branchSpecs = [
        [[-17, 3.14, -0.25], [-11.2, 2.95, -0.2], [-7.7, 2.66, -0.1], [-4.4, 2.55, 0], [-2.5, 2.4, 0.1], [-0.9, 2.05, 0.2], [0.4, 1.98, 0.15]],
        [[-4.5, 6.4, -0.12], [-2.1, 4.8, 0.04], [-0.55, 3.17, 0.06], [0.5, 2.75, 0.1], [2.1, 2.2, 0.2], [3.2, 1.8, 0.1]],
        [[-17, 0.84, -0.35], [-11.2, 0.48, -0.23], [-7.9, 0.61, -0.15], [-4.2, 0.95, 0], [-3.1, 1.3, 0.1], [-2.1, 1.45, 0.2], [-1.35, 1.9, 0.15]],
        [[11.5, 5.7, -0.3], [6.0, 4.15, -0.09], [3.7, 3.05, 0.05], [3.2, 2.95, 0.10], [2.6, 2.45, 0]]
    ];
    branchSpecs.forEach((ctrl, bi) => growBranch(ctrl, bi === 1 ? 0.1 : 0.085, 0, bi * 3.1));

    const flowerCap = lowPower ? 78 : 150;
    while (flowerSpots.length > flowerCap) flowerSpots.splice((Math.random() * flowerSpots.length) | 0, 1);
    const leafCap = lowPower ? 30 : 60;
    while (leafSpots.length > leafCap) leafSpots.splice((Math.random() * leafSpots.length) | 0, 1);

    const blossomG = group(branchG, 0, 0, 0);
    const outerGeo = tintedPetal(0.5, 0.26, 1, '#e8769c', '#ffe9f0');
    const innerGeo = tintedPetal(0.34, 0.2, 1, '#f7a9c0', '#fffafb');
    const leafGeo = tintedPetal(0.42, 0.17, 1, '#3f6e38', '#a6cc74');
    const petalMat = flat('#ffffff', { vertexColors: true, side: THREE.DoubleSide });
    const flowerN = flowerSpots.length;
    const petalsA = new THREE.InstancedMesh(outerGeo, petalMat, flowerN * 5);
    const petalsB = new THREE.InstancedMesh(innerGeo, petalMat, flowerN * 5);
    const centers = new THREE.InstancedMesh(new THREE.SphereGeometry(0.045, 8, 6), flat('#f5c84e'), flowerN);
    const stamens = new THREE.InstancedMesh(new THREE.SphereGeometry(0.016, 5, 4), flat('#fff3b0'), flowerN * 5);
    const leaves = new THREE.InstancedMesh(leafGeo, petalMat, leafSpots.length);
    let cx = 0;
    let cy = 0;
    let cz = 0;
    flowerSpots.forEach((f) => { cx += f.x; cy += f.y; cz += f.z; });
    const centroid = [cx / flowerN, cy / flowerN, cz / flowerN];
    blossomG.position.set(centroid[0], centroid[1], centroid[2]);
    const blossomTint = new THREE.Color();
    flowerSpots.forEach((f, fi) => {
        frame.position.set(f.x - centroid[0], f.y - centroid[1], f.z - centroid[2]);
        frame.rotation.set(f.tilt, f.yaw, 0);
        frame.scale.setScalar(1);
        frame.updateMatrix();
        const warm = 0.88 + Math.random() * 0.24;
        for (let k = 0; k < 5; k++) {
            const a = f.rot + k * (TAU / 5);
            d.position.set(0, 0, 0);
            d.rotation.set(0.5, 0, a);
            d.scale.setScalar(f.s);
            d.updateMatrix();
            tmpM.multiplyMatrices(frame.matrix, d.matrix);
            petalsA.setMatrixAt(fi * 5 + k, tmpM);
            petalsA.setColorAt(fi * 5 + k, blossomTint.setRGB(warm, warm * (0.94 + Math.random() * 0.1), warm));

            d.rotation.set(0.95, 0, a + TAU / 10);
            d.scale.setScalar(f.s * 0.92);
            d.updateMatrix();
            tmpM.multiplyMatrices(frame.matrix, d.matrix);
            petalsB.setMatrixAt(fi * 5 + k, tmpM);
            petalsB.setColorAt(fi * 5 + k, blossomTint.setRGB(1, 1, 1));

            d.position.set(Math.cos(a) * 0.075 * f.s, Math.sin(a) * 0.075 * f.s, 0.1 * f.s);
            d.rotation.set(0, 0, 0);
            d.scale.setScalar(f.s);
            d.updateMatrix();
            tmpM.multiplyMatrices(frame.matrix, d.matrix);
            stamens.setMatrixAt(fi * 5 + k, tmpM);
        }
        d.position.set(0, 0, 0.03 * f.s);
        d.rotation.set(0, 0, 0);
        d.scale.setScalar(f.s * 0.95);
        d.updateMatrix();
        tmpM.multiplyMatrices(frame.matrix, d.matrix);
        centers.setMatrixAt(fi, tmpM);
    });
    leafSpots.forEach((lf, li) => {
        frame.position.set(lf.x - centroid[0], lf.y - centroid[1], lf.z - centroid[2]);
        frame.rotation.set(0.3, (Math.random() - 0.5) * 1.2, 0);
        frame.scale.setScalar(1);
        frame.updateMatrix();
        d.position.set(0, 0, 0);
        d.rotation.set(0.4, 0, lf.rot);
        d.scale.setScalar(lf.s);
        d.updateMatrix();
        tmpM.multiplyMatrices(frame.matrix, d.matrix);
        leaves.setMatrixAt(li, tmpM);
        leaves.setColorAt(li, blossomTint.setRGB(0.9 + Math.random() * 0.2, 0.95 + Math.random() * 0.15, 0.9));
    });
    [petalsA, petalsB, centers, stamens, leaves].forEach((m) => {
        m.frustumCulled = false;
        m.instanceMatrix.needsUpdate = true;
        if (m.instanceColor) m.instanceColor.needsUpdate = true;
        blossomG.add(m);
    });

    const swan = group(core, -1.45, -0.55, -0.35);
    const swanWhite = flat('#fffaf6');
    const swanShade = flat('#f2e6e4');
    add(new THREE.Mesh(new THREE.CylinderGeometry(0.025, 0.03, 1.5, 8), flat('#7a6252')), swan, 0, -1.0, 0);
    blob(swan, 0, 0.05, 0, 0.46, 0.32, 0.26, swanWhite, 18);
    blob(swan, -0.18, -0.06, 0.06, 0.3, 0.2, 0.2, swanShade, 14);

    const neck = strip(curve2([[0.3, 0.16, 0], [0.5, 0.5, 0.04], [0.36, 0.78, 0.06], [0.12, 0.86, 0.06]], 16), (t) => 0.09 - t * 0.02, swanWhite);
    swan.add(neck);
    blob(swan, 0.06, 0.86, 0.06, 0.11, 0.09, 0.08, swanWhite, 12);
    add(new THREE.Mesh(new THREE.ConeGeometry(0.045, 0.14, 6), flat('#f0a24a')), swan, -0.03, 0.85, 0.08).rotation.z = 1.9;

    const wingGeo = petalGeometry(0.62, 0.3, 1);
    const wingUp = add(new THREE.Mesh(wingGeo, swanWhite), swan, -0.05, 0.12, 0.1);
    wingUp.rotation.z = 0.7;
    const wingBack = add(new THREE.Mesh(wingGeo, swanShade), swan, 0.1, 0.1, 0.08);
    wingBack.rotation.z = -0.5;
    wingBack.scale.setScalar(0.85);

    for (let i = 0; i < 3; i++) {
        const tl = add(new THREE.Mesh(petalGeometry(0.36, 0.13, 1), swanWhite), swan, -0.34 - i * 0.04, 0.1 + i * 0.08, 0.02);
        tl.rotation.z = 2.4 + i * 0.3;
    }

    [[0.0, 0.1, 0.18], [-0.16, 0.02, 0.16], [0.16, -0.04, 0.17], [-0.02, -0.1, 0.15]].forEach(([px, py, pz], i) => {
        for (let k = 0; k < 4; k++) {
            const pp = add(new THREE.Mesh(petalGeometry(0.17, 0.085, 1), flat('#f28aa6', { side: THREE.DoubleSide })), swan, px, py, pz);
            pp.rotation.z = k * (TAU / 4) + i;
        }
    });
    const swanGlow = glow(swan, 0xffe0ea, 2.0, 0.34, 0, 0.1, -0.08);

    const girl = group(core, 0.62, -2.5, 0.15);
    const girlIdle = {
        head: [0.55, 0.79, 0.164, 0.185], chest: [0.61, 0.52, 0.28, 0.29], hands: [0.875, 0.777, 0.228, 0.254],
        cloth: { hem: [0.535, 0.21, 0.184, 0.14], sleeves: [[0.517, 0.333, 0.187, 0.108], [0.72, 0.448, 0.112, 0.142]] }
    };
    const girlFig = kit.figure({
        layers: [
            { color: 'chunye.webp', depth: 'chunye-depth.webp', amp: 0.36, z: 0, aspect: 885 / 896, idleMotion: girlIdle },
            { color: 'chunye-hand.webp', depth: 'chunye-depth.webp', amp: 0.36, z: 0.14, aspect: 885 / 896, idleMotion: girlIdle, swayPhase: 0 }
        ],
        width: 3.3, sway: 0.014, swayFreq: 0.75, breath: 0.012,
        lightDir: [0.4, 0.45, 0.8], lightColor: '#fff4f6', lightIntensity: 0.5, ambient: 0.8,
        rim: '#fff0f4', rimAmt: 0.14, order: 20
    });
    girlFig.group.position.set(0, 1.67, 0);
    girl.add(girlFig.group);

    const bird = createChunyeBird(c, core);

    const tailMat = new THREE.ShaderMaterial({
        side: THREE.DoubleSide,
        toneMapped: false,
        fog: false,
        uniforms: { uTime: windUniforms.uTime },
        vertexShader: `
            uniform float uTime;
            attribute vec3 aWave;
            attribute vec3 aColor;
            varying vec3 vCol;
            varying float vSide;
            void main() {
                float t = aWave.z;
                float w = sin(uTime * 2.6 - t * 7.0 + aWave.x) * aWave.y * t;
                float w2 = cos(uTime * 1.7 - t * 4.0 + aWave.x * 1.7) * aWave.y * 0.55 * t;
                vec3 p = position;
                p.x += w;
                p.z += w2;
                p.y += abs(w) * 0.3;
                vCol = aColor * (0.84 + 0.3 * t);
                vSide = uv.x;
                gl_Position = projectionMatrix * modelViewMatrix * vec4(p, 1.0);
            }
        `,
        fragmentShader: `
            varying vec3 vCol;
            varying float vSide;
            void main() {
                vec3 col = mix(vCol, vCol * 1.3, smoothstep(0.3, 0.5, abs(vSide - 0.5)));
                gl_FragColor = vec4(col, 1.0);
                #include <colorspace_fragment>
            }
        `
    });

    function ribbons(specs) {
        const pos = [];
        const uvs = [];
        const waves = [];
        const cols = [];
        const index = [];
        const dir = new THREE.Vector3();
        const side = new THREE.Vector3();
        const col = new THREE.Color();
        let base = 0;
        specs.forEach((s) => {
            dir.set(s.dir[0], s.dir[1], s.dir[2]).normalize();
            side.set(dir.y, -dir.x, 0).normalize();
            col.set(s.color);
            const seg = 20;
            for (let i = 0; i <= seg; i++) {
                const t = i / seg;
                const cx2 = s.from[0] + dir.x * s.len * t;
                const cy2 = s.from[1] + dir.y * s.len * t;
                const cz2 = s.from[2] + dir.z * s.len * t;
                const hw = s.width * 0.5 * (0.55 + 0.45 * Math.sin(t * 3.1 + s.phase));
                pos.push(cx2 - side.x * hw, cy2 - side.y * hw, cz2, cx2 + side.x * hw, cy2 + side.y * hw, cz2);
                uvs.push(0, t, 1, t);
                waves.push(s.phase, s.amp, t, s.phase, s.amp, t);
                cols.push(col.r, col.g, col.b, col.r, col.g, col.b);
            }
            for (let i = 0; i < seg; i++) {
                const a = base + i * 2;
                index.push(a, a + 1, a + 2, a + 1, a + 3, a + 2);
            }
            base += (seg + 1) * 2;
        });
        const geo = new THREE.BufferGeometry();
        geo.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
        geo.setAttribute('uv', new THREE.Float32BufferAttribute(uvs, 2));
        geo.setAttribute('aWave', new THREE.Float32BufferAttribute(waves, 3));
        geo.setAttribute('aColor', new THREE.Float32BufferAttribute(cols, 3));
        geo.setIndex(index);
        const mesh = new THREE.Mesh(geo, tailMat);
        mesh.frustumCulled = false;
        return mesh;
    }

    function kiteTexture(kind, a, b, e) {
        return makeTexture(256, 256, (c, w, h) => {
            const dot = (x, y, r, col) => {
                c.fillStyle = col;
                c.beginPath();
                c.arc(x, y, r, 0, TAU);
                c.fill();
            };
            c.fillStyle = a;
            c.fillRect(0, 0, w, h);
            c.fillStyle = b;
            c.fillRect(w / 2, 0, w / 2, h);
            if (kind === 'swallow') {
                c.fillStyle = e;
                for (let i = 0; i < 4; i++) {
                    const o = i * 0.1;
                    c.beginPath();
                    c.moveTo(w * (0.06 + o), h * 0.74);
                    c.lineTo(w * (0.16 + o), h * 0.3);
                    c.lineTo(w * (0.23 + o), h * 0.3);
                    c.lineTo(w * (0.13 + o), h * 0.74);
                    c.fill();
                    c.beginPath();
                    c.moveTo(w * (0.94 - o), h * 0.74);
                    c.lineTo(w * (0.84 - o), h * 0.3);
                    c.lineTo(w * (0.77 - o), h * 0.3);
                    c.lineTo(w * (0.87 - o), h * 0.74);
                    c.fill();
                }
                c.fillStyle = b;
                c.beginPath();
                c.ellipse(w / 2, h * 0.6, w * 0.1, h * 0.22, 0, 0, TAU);
                c.fill();
                dot(w / 2, h * 0.58, w * 0.06, e);
                dot(w * 0.44, h * 0.09, w * 0.04, e);
                dot(w * 0.56, h * 0.09, w * 0.04, e);
                dot(w * 0.44, h * 0.09, w * 0.018, a);
                dot(w * 0.56, h * 0.09, w * 0.018, a);
            } else {
                dot(w / 2, h * 0.4, w * 0.19, e);
                dot(w / 2, h * 0.4, w * 0.11, a);
                dot(w / 2, h * 0.4, w * 0.05, e);
                c.fillStyle = e;
                c.fillRect(0, h * 0.7, w, h * 0.055);
                c.fillRect(0, h * 0.83, w, h * 0.035);
            }
            for (let i = 0; i < 1400; i++) {
                c.fillStyle = i % 2 ? 'rgba(73,41,32,0.12)' : 'rgba(255,246,216,0.19)';
                c.fillRect(Math.random() * w, Math.random() * h, 1 + Math.random() * 8, 1);
            }
            const crease = c.createLinearGradient(0, 0, w, 0);
            crease.addColorStop(0.43, 'transparent');
            crease.addColorStop(0.5, 'rgba(87,46,43,0.28)');
            crease.addColorStop(0.53, 'rgba(255,234,201,0.23)');
            crease.addColorStop(0.62, 'transparent');
            c.fillStyle = crease;
            c.fillRect(0, 0, w, h);
        });
    }

    function kiteSurface(outline, bow, texture) {
        let minX = Infinity;
        let maxX = -Infinity;
        let minY = Infinity;
        let maxY = -Infinity;
        outline.forEach((p) => {
            minX = Math.min(minX, p[0]); maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]); maxY = Math.max(maxY, p[1]);
        });
        const pos = [0, 0, 0];
        const uvs = [(0 - minX) / (maxX - minX), (0 - minY) / (maxY - minY)];
        const cols = [1, 1, 1];
        outline.forEach((p) => {
            pos.push(p[0], p[1], -Math.abs(p[0]) * bow);
            uvs.push((p[0] - minX) / (maxX - minX), (p[1] - minY) / (maxY - minY));
            const sh = 1 - 0.22 * Math.abs(p[0]);
            cols.push(sh, sh, sh);
        });
        const n = outline.length;
        const index = [];
        for (let i = 0; i < n; i++) index.push(0, 1 + i, 1 + ((i + 1) % n));
        const geo = new THREE.BufferGeometry();
        geo.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
        geo.setAttribute('uv', new THREE.Float32BufferAttribute(uvs, 2));
        geo.setAttribute('color', new THREE.Float32BufferAttribute(cols, 3));
        geo.setIndex(index);
        const mesh = new THREE.Mesh(geo, flat('#ffffff', { map: texture, vertexColors: true, side: THREE.DoubleSide }));
        mesh.frustumCulled = false;
        return mesh;
    }

    function spar(parent, a, b, r, material) {
        const va = new THREE.Vector3(a[0], a[1], a[2]);
        const vb = new THREE.Vector3(b[0], b[1], b[2]);
        const len = va.distanceTo(vb);
        const m = new THREE.Mesh(new THREE.CylinderGeometry(r, r, len, 5), material);
        m.position.copy(va).add(vb).multiplyScalar(0.5);
        m.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), vb.clone().sub(va).normalize());
        parent.add(m);
        return m;
    }

    const bambooMat = flat('#d9b779');
    const bambooDark = flat('#a8814a');
    const lineMat = flat('#fff7ef');
    const swallowOutline = [
        [0, 0.62], [0.16, 0.42], [0.3, 0.34], [0.92, 0.52], [0.78, 0.06], [0.26, -0.14],
        [0.42, -0.86], [0, -0.42], [-0.42, -0.86], [-0.26, -0.14], [-0.78, 0.06], [-0.92, 0.52],
        [-0.3, 0.34], [-0.16, 0.42]
    ];
    const diamondOutline = [[0, 1.0], [0.74, 0.28], [0, -1.0], [-0.74, 0.28]];
    const kites = [];

    function makeKite(spec) {
        const g = group(core, spec.x, spec.y, spec.z);
        const isSwallow = spec.kind === 'swallow';
        const outline = isSwallow ? swallowOutline : diamondOutline;
        const bow = 0.2;
        const topY = isSwallow ? 0.62 : 1.0;
        const bottomY = isSwallow ? -0.42 : -1.0;
        const crossY = isSwallow ? 0.5 : 0.28;
        const crossX = isSwallow ? 0.92 : 0.74;
        g.add(kiteSurface(outline, bow, kiteTexture(spec.kind, spec.colors[0], spec.colors[1], spec.colors[2])));
        spar(g, [0, topY, 0.012], [0, bottomY, 0.012], 0.016, bambooMat);
        spar(g, [0, crossY, 0.014], [crossX, crossY + 0.02, -crossX * bow + 0.014], 0.014, bambooDark);
        spar(g, [0, crossY, 0.014], [-crossX, crossY + 0.02, -crossX * bow + 0.014], 0.014, bambooDark);
        const bridle = [0, crossY - 0.28, 0.42];
        spar(g, [0, crossY, 0.02], bridle, 0.006, lineMat);
        spar(g, [crossX * 0.55, crossY, -crossX * bow * 0.55 + 0.02], bridle, 0.006, lineMat);
        spar(g, [-crossX * 0.55, crossY, -crossX * bow * 0.55 + 0.02], bridle, 0.006, lineMat);
        spar(g, [0, bottomY * 0.55, 0.02], bridle, 0.006, lineMat);
        const tailFrom = [0, isSwallow ? -0.86 : bottomY, 0];
        const specs = [{
            from: tailFrom, dir: [0.34, -1, 0.1], len: spec.tail, width: 0.16, color: spec.colors[2],
            phase: spec.phase, amp: 0.3
        }];
        if (isSwallow) {
            [0.42, -0.42].forEach((sx, si) => {
                specs.push({
                    from: [sx, -0.86, 0], dir: [0.28 + si * 0.1, -1, 0.12], len: spec.tail * 0.62, width: 0.1,
                    color: spec.colors[1], phase: spec.phase + si * 2.1, amp: 0.24
                });
            });
        }
        g.add(ribbons(specs));
        g.scale.setScalar(spec.size);
        const line = new THREE.Mesh(new THREE.CylinderGeometry(0.006, 0.006, 1, 4), lineMat);
        line.frustumCulled = false;
        core.add(line);
        const entry = {
            mesh: g, line, x: spec.x, y: spec.y, z: spec.z, rot: spec.rot,
            phase: spec.phase, size: spec.size, bridle, anchor: spec.anchor
        };
        kites.push(entry);
        return entry;
    }

    makeKite({
        kind: 'swallow', size: 0.86, x: -2.35, y: 0.78, z: -0.45, rot: 0.32, phase: 0.6, tail: 1.5,
        colors: ['#f25c7a', '#ffd166', '#fff3e0'], anchor: [-1.9, -2.42, -0.2]
    });
    makeKite({
        kind: 'diamond', size: 0.6, x: 2.62, y: 1.62, z: -2.3, rot: -0.24, phase: 2.4, tail: 1.3,
        colors: ['#6ec6e8', '#ffd166', '#fff6ea'], anchor: [1.7, -2.4, -1.4]
    });
    makeKite({
        kind: 'diamond', size: 0.42, x: 0.15, y: 2.48, z: -4.6, rot: 0.18, phase: 4.1, tail: 1.2,
        colors: ['#f59ac0', '#8fd6a8', '#fff6ea'], anchor: [-0.4, -2.4, -3.2]
    });
    makeKite({
        kind: 'swallow', size: 0.5, x: 3.55, y: 0.55, z: -3.6, rot: -0.3, phase: 5.3, tail: 1.3,
        colors: ['#7c6bd8', '#ffd166', '#ffe9d6'], anchor: [2.6, -2.4, -2.6]
    });

    const fallCount = lowPower ? 150 : 330;
    const fallBase = petalGeometry(0.5, 0.24, 1);
    fallBase.translate(0, -0.25, 0);
    const fallGeo = new THREE.InstancedBufferGeometry();
    fallGeo.setIndex(fallBase.index);
    fallGeo.setAttribute('position', fallBase.attributes.position);
    const fSeed = new Float32Array(fallCount * 4);
    const fOrigin = new Float32Array(fallCount * 3);
    const fTint = new Float32Array(fallCount * 3);
    const fallPalette = ['#ffd7e2', '#f6a8bc', '#fff2f6', '#f9c0d0'].map((v) => new THREE.Color(v));
    for (let i = 0; i < fallCount; i++) {
        fSeed[i * 4] = Math.random();
        fSeed[i * 4 + 1] = 0.42 + Math.random() * 0.55;
        fSeed[i * 4 + 2] = 0.1 + Math.random() * 0.11;
        fSeed[i * 4 + 3] = Math.random();
        fOrigin[i * 3] = 0.2 + (Math.random() * 2 - 1) * 4.2;
        fOrigin[i * 3 + 1] = Math.random() * 5.6;
        fOrigin[i * 3 + 2] = 0.32 + Math.random() * 2.6;
        fallPalette[i % fallPalette.length].toArray(fTint, i * 3);
    }
    fallGeo.setAttribute('aSeed', new THREE.InstancedBufferAttribute(fSeed, 4));
    fallGeo.setAttribute('aOrigin', new THREE.InstancedBufferAttribute(fOrigin, 3));
    fallGeo.setAttribute('aTint', new THREE.InstancedBufferAttribute(fTint, 3));
    fallGeo.instanceCount = fallCount;
    const fallUniforms = {
        uTime: { value: 0 },
        uYMin: { value: -2.3 },
        uYSpan: { value: 5.6 }
    };
    const fallMat = new THREE.ShaderMaterial({
        transparent: true,
        depthWrite: false,
        side: THREE.DoubleSide,
        toneMapped: false,
        fog: false,
        uniforms: fallUniforms,
        vertexShader: `
            uniform float uTime;
            uniform float uYMin;
            uniform float uYSpan;
            attribute vec4 aSeed;
            attribute vec3 aOrigin;
            attribute vec3 aTint;
            varying vec3 vCol;
            varying float vAlpha;

            vec3 rotX(vec3 p, float a) { float c = cos(a); float s = sin(a); return vec3(p.x, p.y * c - p.z * s, p.y * s + p.z * c); }
            vec3 rotY(vec3 p, float a) { float c = cos(a); float s = sin(a); return vec3(p.x * c + p.z * s, p.y, -p.x * s + p.z * c); }
            vec3 rotZ(vec3 p, float a) { float c = cos(a); float s = sin(a); return vec3(p.x * c - p.y * s, p.x * s + p.y * c, p.z); }

            void main() {
                float t = uTime;
                float y = mod(aOrigin.y - t * aSeed.y, uYSpan);
                float k = y / uYSpan;
                float ph = aSeed.x * 6.2831;
                vec3 c = vec3(
                    aOrigin.x + sin(t * 0.52 + ph) * 0.5 - k * 1.5,
                    uYMin + y,
                    aOrigin.z + cos(t * 0.41 + ph * 1.7) * 0.28);
                float spin = t * (0.9 + aSeed.w * 1.4) + ph * 3.0;
                float flip = t * (1.6 + aSeed.x * 1.8) + ph * 5.0;
                vec3 p = position * aSeed.z;
                vec3 n = vec3(0.0, 0.0, 1.0);
                p = rotX(p, flip);
                n = rotX(n, flip);
                p = rotY(p, spin * 0.5);
                n = rotY(n, spin * 0.5);
                p = rotZ(p, spin);
                n = rotZ(n, spin);
                float lit = 0.66 + 0.34 * abs(dot(n, normalize(vec3(-0.3, 0.75, 0.6))));
                vCol = aTint * lit;
                vAlpha = smoothstep(0.0, 0.05, k) * (1.0 - smoothstep(0.93, 1.0, k));
                gl_Position = projectionMatrix * modelViewMatrix * vec4(c + p, 1.0);
            }
        `,
        fragmentShader: `
            varying vec3 vCol;
            varying float vAlpha;
            void main() {
                gl_FragColor = vec4(vCol, vAlpha * 0.92);
                #include <colorspace_fragment>
            }
        `
    });
    const fall = new THREE.Mesh(fallGeo, fallMat);
    fall.frustumCulled = false;
    fall.renderOrder = 30;
    core.add(fall);

    const look = {
        bg: 0xf7bccd, fog: 0xf6c3d2, fogDensity: 0.003,
        hemiSky: 0xfff2f6, hemiGround: 0xe7a8bd, hemiIntensity: 1,
        moonColor: 0xffffff, moonIntensity: 1,
        fillColor: 0xffd8e2, fillIntensity: 0.6,
        exposure: 1.0
    };

    let enterE = 1;
    let birdFly = 0;
    let blossomBurst = 0;
    let swanPulse = 0;
    let girlPulse = 0;
    let kiteGust = 0;
    let petalTime = 0;

    function activate() {
        birdFly = 0;
        bird.reset();
        blossomBurst = 0;
        swanPulse = 0;
        girlPulse = 0;
        kiteGust = 0;
    }

    function enter(p) { enterE = p; }
    function triggerBird() {
        birdFly = 1;
        blossomBurst = Math.max(blossomBurst, 0.5);
    }
    function triggerBlossom() { blossomBurst = 1; }
    function triggerSwan() { swanPulse = 1; girlPulse = 0.5; girlFig.impulse(0.5); }
    function triggerGirl() { girlPulse = 1; birdFly = Math.max(birdFly, 0.4); girlFig.impulse(1); }
    function triggerKite() { kiteGust = 1; blossomBurst = Math.max(blossomBurst, 0.35); }


    const upAxis = new THREE.Vector3(0, 1, 0);
    const kiteVec = new THREE.Vector3();
    const kiteDir = new THREE.Vector3();

    function update(dt, t) {
        const ent = easeOut(enterE);
        windUniforms.uTime.value = t;
        windUniforms.uGust.value = blossomBurst;
        petalTime += dt * (1 + blossomBurst * 1.4);
        fallUniforms.uTime.value = petalTime;
        birdFly *= Math.exp(-dt * 1.1);
        blossomBurst *= Math.exp(-dt * 1.3);
        swanPulse *= Math.exp(-dt * 1.4);
        girlPulse *= Math.exp(-dt * 1.2);
        kiteGust *= Math.exp(-dt * 0.9);

        branchG.rotation.z = Math.sin(t * 0.5) * 0.008 + blossomBurst * Math.sin(t * 3.4) * 0.012;
        branchG.position.y = Math.sin(t * 0.42) * 0.02;
        blossomG.scale.setScalar(1 + blossomBurst * 0.05 + Math.sin(t * 1.1) * 0.012);

        const inhale = Math.sin(t * 1.54 + 0.21 * Math.sin(t * 0.32));
        const glance = Math.sin(t * 0.73 + 0.44);
        const reach = Math.sin(t * 0.94 - 0.54) * 0.76 + Math.sin(t * 1.71 + 0.25) * 0.24 + kiteGust * 0.45;
        const handX = reach * 0.043;
        const handY = reach * 0.107 + inhale * 0.017;
        girl.position.y = -2.5 + inhale * 0.013;
        girl.rotation.z = Math.sin(t * 0.57) * 0.013 - girlPulse * 0.03;
        const clothWind = 0.044 + 0.018 * Math.sin(t * 0.67 + 0.8) + kiteGust * 0.03;
        for (let layer = 0; layer < 2; layer++) {
            girlFig.setIdlePose(layer, glance * 0.075, inhale * 0.048, handX, handY);
            girlFig.setClothWind(layer, clothWind);
        }
        girlFig.update(dt, t);

        bird.update(dt, birdFly);

        swan.position.y = -0.55 + Math.sin(t * 0.6 + 1) * 0.05;
        swan.rotation.z = Math.sin(t * 0.4) * 0.03;
        wingUp.rotation.z = 0.7 + Math.sin(t * 0.8) * 0.08 + swanPulse * 0.25;
        swanGlow.material.opacity = (0.26 + swanPulse * 0.4 + Math.sin(t * 1.2) * 0.04) * (0.4 + 0.6 * ent);
        swanGlow.scale.setScalar(2.0 + swanPulse * 1.1);

        for (let i = 0; i < kites.length; i++) {
            const k = kites[i];
            const ph = k.phase;
            const sway = Math.sin(t * 0.62 + ph) + kiteGust * Math.sin(t * 2.6 + ph) * 0.6;
            k.mesh.position.set(
                k.x + Math.sin(t * 0.27 + ph * 1.3) * 0.16 + kiteGust * 0.12 * Math.sin(t * 1.9 + ph),
                k.y + Math.sin(t * 0.43 + ph) * 0.14 + kiteGust * 0.1,
                k.z + Math.cos(t * 0.31 + ph) * 0.1);
            k.mesh.rotation.set(
                0.12 + Math.sin(t * 0.5 + ph) * 0.1,
                Math.sin(t * 0.38 + ph * 0.7) * 0.26 + kiteGust * 0.12 * sway,
                k.rot + sway * 0.11);
            kiteVec.set(k.bridle[0], k.bridle[1], k.bridle[2]).multiplyScalar(k.size).applyEuler(k.mesh.rotation).add(k.mesh.position);
            kiteDir.set(kiteVec.x - k.anchor[0], kiteVec.y - k.anchor[1], kiteVec.z - k.anchor[2]);
            const len = kiteDir.length();
            k.line.position.set((kiteVec.x + k.anchor[0]) / 2, (kiteVec.y + k.anchor[1]) / 2, (kiteVec.z + k.anchor[2]) / 2);
            k.line.quaternion.setFromUnitVectors(upAxis, kiteDir.divideScalar(len));
            k.line.scale.set(1, len, 1);
        }
    }

    return {
        group: g0, look, update, activate, enter, actions: [triggerBird, triggerKite, triggerBlossom, triggerSwan, triggerGirl],
        sky: { zenith: '#fbd9e2', horizon: '#f0a2ba' },
        mist: { flash: 0.85, flashWidth: 0.3, tintMix: 0.4, spark: 1.2 },
        dive: { depth: 0.9, drop: 0.03, side: 0.2, roll: 0.015 },
        distWide: 1.0, distNarrow: 1.2, targetWide: 1.5, targetNarrow: 1.17
    };
}
