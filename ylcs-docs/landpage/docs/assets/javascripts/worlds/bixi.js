import { createBixiMaterials } from './bixi-materials.js';

function createTeaBanner(c, parent, timber) {
    const { THREE, lowPower, add, group, blob, lathe, makeTexture, lerp } = c;
    const wideX = 3.48;
    const stand = group(parent, wideX, -1.295, 0.26);
    stand.rotation.y = -0.11;
    const brass = new THREE.MeshStandardMaterial({ color: '#a78453', metalness: 0.47, roughness: 0.34 });
    const darkWood = timber.clone();
    darkWood.color.set('#675247');
    const crossbarY = 2.92;
    const poleHeight = crossbarY + 0.08;
    const clothWidth = 1.72;
    const clothHeight = 1.38;

    lathe(stand, 0, 0, 0, [[0, 0], [0.105, 0], [0.12, 0.019], [0.09, 0.049],
        [0.068, 0.056], [0.064, 0.118], [0.043, 0.14]], brass, 18);
    add(new THREE.Mesh(new THREE.CylinderGeometry(0.025, 0.036, poleHeight, 14), darkWood), stand, 0, poleHeight * 0.5 + 0.03, 0);
    blob(stand, 0, poleHeight + 0.10, 0, 0.046, 0.058, 0.046, brass, 16);
    const rod = add(new THREE.Mesh(new THREE.CylinderGeometry(0.018, 0.018, clothWidth + 0.19, 12), darkWood),
        stand, -clothWidth * 0.5 - 0.045, crossbarY, 0);
    rod.rotation.z = Math.PI / 2;
    const hardware = new THREE.SphereGeometry(0.023, 12, 8);
    for (const x of [0.055, -clothWidth - 0.145]) add(new THREE.Mesh(hardware, brass), stand, x, crossbarY, 0);
    const loop = new THREE.TorusGeometry(0.029, 0.006, 6, 14);
    for (const x of [-0.14, 0.035 - clothWidth]) {
        add(new THREE.Mesh(loop, brass), stand, x, crossbarY - 0.014, 0).rotation.y = Math.PI / 2;
    }

    const geometry = new THREE.PlaneGeometry(clothWidth, clothHeight, lowPower ? 9 : 16, lowPower ? 6 : 11);
    const material = new THREE.MeshBasicMaterial({ side: THREE.DoubleSide, toneMapped: false });
    const cloth = add(new THREE.Mesh(geometry, material), stand, -clothWidth * 0.5 - 0.052,
        crossbarY - 0.045 - clothHeight * 0.5, 0.006);
    cloth.visible = false;
    new THREE.ImageLoader().load(new URL('../../media/preview.webp', import.meta.url).href, (image) => {
        const hem = 18;
        const texture = makeTexture(image.naturalWidth + hem * 2, image.naturalHeight + hem * 2, (ctx, w, h) => {
            const ground = ctx.createLinearGradient(0, 0, w, h);
            ground.addColorStop(0, '#364755');
            ground.addColorStop(0.6, '#243343');
            ground.addColorStop(1, '#415567');
            ctx.fillStyle = ground;
            ctx.fillRect(0, 0, w, h);
            ctx.drawImage(image, hem, hem);
            ctx.strokeStyle = 'rgba(231,211,166,.88)';
            ctx.lineWidth = 2;
            ctx.strokeRect(13, 13, w - 26, h - 26);
            ctx.setLineDash([3, 5]);
            ctx.strokeStyle = 'rgba(223,235,241,.48)';
            ctx.strokeRect(7, 7, w - 14, h - 14);
        });
        material.map = texture;
        material.needsUpdate = true;
        cloth.visible = true;
    });

    const positions = geometry.getAttribute('position');
    const uv = geometry.getAttribute('uv');
    positions.setUsage(THREE.DynamicDrawUsage);
    return {
        place(aspect) {
            stand.position.x = lerp(2.23, wideX, THREE.MathUtils.smoothstep(aspect, 0.5, 1));
        },
        update(time) {
            if (!cloth.visible) return;
            for (let i = 0; i < positions.count; i++) {
                const across = 1 - uv.getX(i);
                const drop = 1 - uv.getY(i);
                const fold = Math.sin(across * Math.PI * 3 - time * 1.35 + drop * 1.5);
                positions.setZ(i, drop * (0.014 + across * 0.022) * fold);
            }
            positions.needsUpdate = true;
        }
    };
}

export function createBixiWorld(c) {
    const { kit, THREE, lowPower, basePath, makeTexture, clamp01, easeOut, lerp, flat, add, group, blob, lathe, curve2, strip, screenLayer, vignetteAlpha, makeFalling, makeBackdrop, glow } = c;
    const g0 = new THREE.Group();
    g0.position.set(0, 1.95, 0);
    const core = group(g0, -0.46, -0.28, 0);
    core.scale.setScalar(1.18);
    const materials = createBixiMaterials(c);
    const teaBanner = createTeaBanner(c, core, materials.timber);

    const backdrop = makeBackdrop({
        top: '#8fb6d6', mid: '#d9ebf7', bottom: '#e9f4fb', accent: '#ffffff',
        seed: 1.3, cloud: 0.55, bright: 1, vignette: 0.3, horizonY: 0.05
    });
    g0.add(backdrop.mesh);

    const snowBankTexture = new THREE.TextureLoader().load(basePath + 'bixi-snow-bank.webp', () => {
        snowBank.visible = true;
    });
    snowBankTexture.colorSpace = THREE.SRGBColorSpace;
    const snowBank = screenLayer(snowBankTexture, { order: -9 });
    snowBank.visible = false;
    snowBank.material.transparent = false;
    snowBank.material.uniforms.uTint = { value: new THREE.Color('#dfe8fa') };
    snowBank.material.fragmentShader = `
        uniform sampler2D uMap;
        uniform vec3 uTint;
        varying vec2 vUv;
        void main() {
            gl_FragColor = vec4(texture2D(uMap, vUv).rgb * uTint, 1.0);
            #include <colorspace_fragment>
        }
    `;
    g0.add(snowBank);
    const viewSize = new THREE.Vector2();
    let snowBankAspect = 0;

    function place(_camera, renderer) {
        renderer.getSize(viewSize);
        const aspect = viewSize.x / Math.max(1, viewSize.y);
        teaBanner.place(aspect);
        if (!snowBank.visible) return;
        if (aspect === snowBankAspect) return;
        snowBankAspect = aspect;
        const imageAspect = snowBankTexture.image.width / snowBankTexture.image.height;
        const width = Math.min(1, aspect / imageAspect);
        const height = Math.min(1, imageAspect / aspect);
        snowBank.material.uniforms.uFrame.value.set(width, height, (1 - width) * 0.56, (1 - height) * 0.53);
    }

    const iceUniforms = {
        uTime: { value: 0 },
        uRipple: { value: new THREE.Vector4(0, 0, -100, 0) },
        uFlash: { value: 0 }
    };
    const iceMat = new THREE.ShaderMaterial({
        fog: false,
        toneMapped: false,
        transparent: true,
        depthWrite: false,
        uniforms: iceUniforms,
        vertexShader:  `
            varying vec3 vWorld;
            void main() {
                vec4 w = modelMatrix * vec4(position, 1.0);
                vWorld = w.xyz;
                gl_Position = projectionMatrix * viewMatrix * w;
            }
        `,
        fragmentShader:  `
            uniform float uTime;
            uniform vec4 uRipple;
            uniform float uFlash;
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

            float fissure(vec2 p) {
                vec2 cell = floor(p);
                vec2 offset = fract(p);
                float first = 10.0;
                float second = 10.0;
                for (int y = -1; y <= 1; y++) {
                    for (int x = -1; x <= 1; x++) {
                        vec2 n = vec2(float(x), float(y));
                        vec2 key = cell + n;
                        vec2 edge = n + 0.16 + 0.68 * vec2(hash(key), hash(key + 31.0)) - offset;
                        float distance = dot(edge, edge);
                        second = min(second, max(first, distance));
                        first = min(first, distance);
                    }
                }
                return second - first;
            }

            void main() {
                vec2 p = vWorld.xz * 0.42;
                vec2 warp = vec2(fbm(p), fbm(p + vec2(4.2, 1.3)));
                float frost = fbm(p * 2.1 + warp * 2.8);
                float crust = fbm(p * 8.9 + warp * 2.0);
                float meander = sin(p.y * 1.36) * 0.87 + sin(p.y * 2.1 + 0.4) * 0.28 + 0.42;
                float channel = 1.0 - smoothstep(0.14, 0.51, abs(p.x - meander) + frost * 0.23);
                vec3 eye = normalize(cameraPosition - vWorld);
                float glancing = pow(1.0 - max(0.0, eye.y), 3.7);
                float ripples = sin(vWorld.z * 14.5 + uTime * 1.65 + sin(vWorld.x * 5.1) * 2.2)
                    * 0.52 + sin(vWorld.z * 24.0 - vWorld.x * 6.0 + uTime * 2.55) * 0.22;
                float skim = smoothstep(0.30, 0.66, ripples) * (0.20 + glancing * 0.80);

                float hairline = fissure(p * vec2(4.6, 2.9) + warp * 0.9);
                float edgeWidth = clamp(fwidth(hairline), 0.006, 0.061);
                float vein = 1.0 - smoothstep(0.005, 0.021 + edgeWidth, hairline);
                vec3 deep = vec3(0.095, 0.22, 0.33);
                vec3 iceC = vec3(0.30, 0.49, 0.65);
                vec3 snowC = vec3(0.82, 0.90, 0.958);
                vec3 col = mix(deep, iceC, smoothstep(0.25, 0.65, frost));
                col += vec3(0.36, 0.50, 0.60) * vein * (0.22 + crust * 0.52);
                col += vec3(0.18, 0.28, 0.39) * glancing;
                float powder = smoothstep(0.48, 0.78, frost + crust * 0.25);
                col = mix(col, snowC * (0.89 + crust * 0.13), powder);
                vec3 water = mix(vec3(0.077, 0.18, 0.25), vec3(0.29, 0.48, 0.64), glancing);
                water += vec3(0.37, 0.52, 0.65) * skim * 0.48;
                col = mix(col, water, channel * 0.92);

                vec2 g = floor(vWorld.xz * 22.0);
                float tw = hash(g);
                float glint = pow(0.5 + 0.5 * sin(uTime * (1.2 + tw) + hash(g + 17.0) * 6.283), 6.0);
                float spark = step(0.989, tw) * powder * glint;
                col += vec3(0.33, 0.39, 0.47) * spark;

                float age = uTime - uRipple.z;
                if (uRipple.w > 0.001 && age >= 0.0 && age < 3.6) {
                    float d = length(vWorld.xz - uRipple.xy);
                    float front = age * 1.15;
                    float ring = exp(-pow((d - front) / (0.16 + age * 0.06), 2.0));
                    col += vec3(0.75, 0.92, 1.0) * ring * (1.0 - smoothstep(2.2, 3.6, age)) * 1.1;
                }
                col += vec3(0.18, 0.22, 0.26) * uFlash;

                float fade = smoothstep(-6.7, -2.0, vWorld.z);
                gl_FragColor = vec4(col, fade * 0.87);
                #include <colorspace_fragment>
            }
        `
    });
    const ice = new THREE.Mesh(new THREE.PlaneGeometry(46, 40, 1, 1), iceMat);
    ice.rotation.x = -Math.PI / 2;
    ice.position.set(0.5, -1.49, -8);
    core.add(ice);

    const bambooGroup = group(core, 0, 0, 0.6);
    const leafGeo = new THREE.PlaneGeometry(1, 1, 4, 12);
    const leafVertices = leafGeo.attributes.position;
    const leafUvs = leafGeo.attributes.uv;
    for (let i = 0; i < leafVertices.count; i++) {
        const x = leafUvs.getX(i) * 2 - 1;
        const t = leafUvs.getY(i);
        const width = Math.pow(Math.sin(Math.PI * t), 0.89) * (0.11 - 0.028 * t);
        leafVertices.setXYZ(i, x * width, t * 0.74, (1 - x * x) * width * 0.23 - t * t * 0.075);
    }
    leafGeo.computeVertexNormals();

    function buildBamboo(sideX, flip) {
        const sign = flip ? -1 : 1;
        const base = [sideX, 2.5, 0];
        const mid = [sideX - sign * 1.9, 2.15, 0.1];
        const tip = [sideX - sign * 3.5, 0.85, 0.2];
        const stalk = strip(curve2([base, mid, tip], 26), (t) => 0.075 * (1 - t * 0.72), materials.stalk);
        bambooGroup.add(stalk);
        for (let i = 1; i < 5; i++) {
            const p = curve2([base, mid, tip], 12)[i * 2];
            const node = add(new THREE.Mesh(new THREE.TorusGeometry(0.062 * (1 - i * 0.13), 0.012, 4, 8), materials.stalk), bambooGroup, p[0], p[1], p[2] + 0.02);
            node.rotation.z = 1.1 + i * 0.1;
        }
        const branches = [
            [[mid[0], mid[1], 0.1], [mid[0] - sign * 0.85, mid[1] + 0.5, 0.2], [mid[0] - sign * 1.5, mid[1] + 0.35, 0.3]],
            [[tip[0] + sign * 1.2, tip[1] + 0.55, 0.2], [tip[0], tip[1] + 0.05, 0.25], [tip[0] - sign * 0.7, tip[1] - 0.45, 0.3]],
            [[base[0] - sign * 1.1, base[1] - 0.35, 0.05], [base[0] - sign * 2.1, base[1] - 0.3, 0.1], [base[0] - sign * 2.9, base[1] - 0.75, 0.15]]
        ];
        branches.forEach((b, bi) => {
            const pts = curve2(b, 12);
            bambooGroup.add(strip(pts, (t) => 0.035 * (1 - t * 0.8), materials.stalk));
            const n = lowPower ? 12 : 22;
            const leaves = new THREE.InstancedMesh(leafGeo, materials.leaf, n);
            const snowLeaves = new THREE.InstancedMesh(leafGeo, materials.snowLeaf, Math.ceil(n / 3));
            const d = new THREE.Object3D();
            const green = new THREE.Color();
            let snowIndex = 0;
            for (let k = 0; k < n; k++) {
                const a = k / n;
                const point = pts[Math.floor((0.39 + a * 0.60) * pts.length)];
                const side = k % 2 ? 1 : -1;
                d.position.set(point[0], point[1], point[2] + Math.sin(k * 0.88) * 0.09);
                d.rotation.set(side * (0.24 + Math.sin(k * 1.27) * 0.26), Math.sin(k * 0.68) * 0.43,
                    sign * (1.14 + bi * 0.16) + side * (0.48 + 0.30 * Math.sin(k * 2.6)));
                d.scale.set(0.69 + (k % 4) * 0.12, 0.72 + (k % 5) * 0.10, 1);
                d.updateMatrix();
                leaves.setMatrixAt(k, d.matrix);
                green.setHSL(0.25 + k % 4 * 0.026, 0.12, 0.72 + k % 5 * 0.044);
                leaves.setColorAt(k, green);
                if (k % 3 === 0) {
                    d.position.z += 0.006;
                    d.updateMatrix();
                    snowLeaves.setMatrixAt(snowIndex++, d.matrix);
                }
            }
            bambooGroup.add(leaves, snowLeaves);
        });
    }
    buildBamboo(-4.3, false);
    buildBamboo(4.6, true);

    const lampPivot = group(core, 0.2, 3.4, 0.45);
    const lampBody = group(lampPivot, 0, -1.0, 0);
    const frameWood = materials.lacquer;
    lampPivot.add(strip([[0, 0, 0], [0, -0.72, 0]], 0.012, flat('#6a5540')));
    const lampPanel = new THREE.Mesh(new THREE.BoxGeometry(0.38, 0.51, 0.27), materials.paper);
    lampBody.add(lampPanel);
    for (let face = 0; face < 4; face++) {
        const side = group(lampBody, 0, 0, 0);
        side.rotation.y = face * Math.PI / 2;
        const width = face % 2 ? 0.27 : 0.38;
        const depth = face % 2 ? 0.197 : 0.143;
        for (const x of [-width * 0.29, 0, width * 0.29]) {
            add(new THREE.Mesh(new THREE.BoxGeometry(0.013, 0.50, 0.019), frameWood), side, x, 0, depth);
        }
        for (const y of [-0.16, 0.16]) {
            add(new THREE.Mesh(new THREE.BoxGeometry(width, 0.016, 0.019), frameWood), side, 0, y, depth);
        }
    }
    for (const sx of [-0.2, 0.2]) {
        for (const sz of [-0.145, 0.145]) {
            add(new THREE.Mesh(new THREE.BoxGeometry(0.032, 0.56, 0.032), frameWood), lampBody, sx, 0, sz);
        }
    }
    for (const sy of [-0.27, 0.27]) {
        add(new THREE.Mesh(new THREE.BoxGeometry(0.46, 0.04, 0.34), frameWood), lampBody, 0, sy, 0);
    }
    add(new THREE.Mesh(new THREE.BoxGeometry(0.5, 0.03, 0.37), frameWood), lampBody, 0, 0.31, 0);
    add(new THREE.Mesh(new THREE.BoxGeometry(0.42, 0.02, 0.32), frameWood), lampBody, 0, -0.3, 0);
    for (const sx of [-0.42, 0.42]) {
        lampBody.add(strip(curve2([[sx * 0.55, 0.2, 0], [sx * 0.75, 0.02, 0], [sx * 0.8, -0.32, 0]], 8),
            (t) => 0.035 * (1 - t * 0.55), flat('#6b7a86')));
    }
    const lampGlow = glow(lampBody, 0xffd08a, 2.2, 0.6, 0, 0, 0.14);
    const lampGlow2 = glow(lampBody, 0xfff0cf, 4.2, 0.2, 0, 0, 0.16);

    const standWood = materials.lacquer;
    const needles = new THREE.LineBasicMaterial({ vertexColors: true });
    const needleColor = new THREE.Color();
    function buildStand(x, mirror) {
        const st = group(core, x, 0, 0.95);
        const topY = -0.35;
        for (const sx of [-0.22, 0.22]) {
            for (const sz of [-0.16, 0.16]) {
                add(new THREE.Mesh(new THREE.BoxGeometry(0.045, 1.9, 0.045), standWood), st, sx, topY - 0.95, sz);
            }
        }
        add(new THREE.Mesh(new THREE.BoxGeometry(0.58, 0.06, 0.44), standWood), st, 0, topY, 0);
        add(new THREE.Mesh(new THREE.BoxGeometry(0.5, 0.04, 0.36), standWood), st, 0, topY - 1.15, 0);
        lathe(st, 0, topY + 0.04, 0, [[0.0, 0], [0.17, 0], [0.2, 0.07], [0.16, 0.15], [0.13, 0.16], [0.12, 0.15]], materials.slate, 24);
        st.add(strip(curve2([[0, topY + 0.16, 0], [0.1 * mirror, topY + 0.42, 0.04], [-0.06 * mirror, topY + 0.62, 0.02], [0.12 * mirror, topY + 0.76, 0.05]], 14),
            (t) => 0.05 * (1 - t * 0.6), materials.stem));
        const layers = [[0.0, 0.5, 0.36, 0.1], [0.16 * mirror, 0.68, 0.3, 0.09], [-0.12 * mirror, 0.8, 0.24, 0.08]];
        const points = [];
        const colors = [];
        layers.forEach(([lx, ly, lr, lh]) => {
            for (let i = 0; i < (lowPower ? 9 : 14); i++) {
                const a = i * 2.39;
                const r = lr * (0.20 + 0.8 * Math.sqrt(i / 14));
                const x = lx + Math.cos(a) * r;
                const z = 0.03 + Math.sin(a) * r * 0.64;
                const y = topY + ly + (1 - r / lr) * lh + Math.sin(i * 3.1) * 0.029;
                if (i % 2 === 0) blob(st, x, y + 0.027, z, 0.044 + (i % 3) * 0.029, 0.022 + (i % 3) * 0.006, 0.057, materials.snow, 9);
                for (let j = 0; j < 22; j++) {
                    const angle = j * 2.39;
                    const length = 0.036 + Math.random() * 0.072;
                    points.push(x + Math.cos(angle) * 0.019, y, z + Math.sin(angle) * 0.019,
                        x + Math.cos(angle) * length, y + (Math.random() - 0.44) * 0.09, z + Math.sin(angle) * length);
                    colors.push(0.033, 0.083, 0.058);
                    needleColor.setHSL(0.34 + Math.random() * 0.12, 0.19 + Math.random() * 0.19, 0.21 + Math.random() * 0.25);
                    colors.push(needleColor.r, needleColor.g, needleColor.b);
                }
            }
        });
        const geometry = new THREE.BufferGeometry();
        geometry.setAttribute('position', new THREE.Float32BufferAttribute(points, 3));
        geometry.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));
        st.add(new THREE.LineSegments(geometry, needles));
    }
    buildStand(-3.35, 1);
    buildStand(3.25, -1);

    add(new THREE.Mesh(new THREE.BoxGeometry(7.4, 0.115, 3.6), materials.timber), core, 0, -1.383, 1.2);
    const plank = new THREE.BoxGeometry(7.4, 0.033, 0.292);
    const plankTones = ['#bab0a3', '#a49386', '#c9b6a5', '#a8978e'].map(tone => {
        const finish = materials.timber.clone();
        finish.color.set(tone);
        return finish;
    });
    for (let row = 0; row < 12; row++) {
        const board = add(new THREE.Mesh(plank, plankTones[row % plankTones.length]), core, 0, -1.307, -0.45 + row * 0.3);
        board.rotation.y = row % 3 === 0 ? Math.PI : 0;
    }
    const matTop = add(new THREE.Mesh(new THREE.PlaneGeometry(4.6, 2.0), materials.weave), core, 0, -1.276, 1.5);
    matTop.rotation.x = -Math.PI / 2;

    const table = group(core, 0.05, -1.04, 1.54);
    const tableWood = materials.lacquer;
    add(new THREE.Mesh(new THREE.BoxGeometry(1.5, 0.075, 0.72), tableWood), table, 0, 0, 0);
    add(new THREE.Mesh(new THREE.BoxGeometry(1.58, 0.02, 0.78), materials.timber), table, 0, 0.045, 0);
    for (const sx of [-0.62, 0.62]) {
        for (const sz of [-0.28, 0.28]) {
            add(new THREE.Mesh(new THREE.BoxGeometry(0.06, 0.22, 0.06), tableWood), table, sx, -0.14, sz);
        }
    }
    lathe(table, 0.12, 0.05, -0.08, [[0, 0], [0.078, 0.01], [0.081, 0.026], [0.13, 0.08],
        [0.13, 0.13], [0.094, 0.174], [0.068, 0.18], [0.066, 0.174], [0, 0.174]], materials.celadon, 32);
    lathe(table, 0.12, 0.223, -0.08, [[0, 0], [0.067, 0.001], [0.074, 0.008], [0.055, 0.024],
        [0.020, 0.028], [0.018, 0.041], [0, 0.044]], materials.celadon, 28);
    add(new THREE.Mesh(new THREE.TorusGeometry(0.069, 0.013, 8, 20, Math.PI * 1.5), materials.celadon),
        table, 0.247, 0.166, -0.08).rotation.z = -0.78;
    const spout = new THREE.TubeGeometry(new THREE.CatmullRomCurve3([
        new THREE.Vector3(0.016, 0.123, -0.08), new THREE.Vector3(-0.052, 0.145, -0.075), new THREE.Vector3(-0.116, 0.211, -0.068)
    ]), 13, 0.027, 10, false);
    table.add(new THREE.Mesh(spout, materials.celadon));
    for (const [x, z, size, finish] of [[-0.42, 0.10, 0.068, materials.porcelain], [0.02, 0.24, 0.074, materials.slate]]) {
        lathe(table, x, 0.05, z, [[0, 0], [size * 0.63, 0.004], [size * 0.71, 0.015], [size, 0.066],
            [size, 0.074], [size * 0.89, 0.073], [size * 0.73, 0.033], [0, 0.024]], finish, 28);
        add(new THREE.Mesh(new THREE.CylinderGeometry(size * 0.85, size * 0.8, 0.005, 28), materials.tea), table, x, 0.108, z);
    }
    const steamTexture = makeTexture(128, 256, (ctx, w, h) => {
        const edge = ctx.createLinearGradient(0, 0, w, 0);
        edge.addColorStop(0, 'transparent');
        edge.addColorStop(0.36, 'rgba(255,255,255,0.58)');
        edge.addColorStop(0.5, '#ffffff');
        edge.addColorStop(0.68, 'rgba(255,255,255,0.43)');
        edge.addColorStop(1, 'transparent');
        ctx.fillStyle = edge;
        ctx.fillRect(0, 0, w, h);
        ctx.globalCompositeOperation = 'destination-in';
        const fade = ctx.createLinearGradient(0, 0, 0, h);
        fade.addColorStop(0, 'transparent');
        fade.addColorStop(0.22, 'rgba(255,255,255,0.42)');
        fade.addColorStop(0.68, '#ffffff');
        fade.addColorStop(0.95, '#ffffff');
        fade.addColorStop(1, 'transparent');
        ctx.fillStyle = fade;
        ctx.fillRect(0, 0, w, h);
        ctx.globalCompositeOperation = 'destination-out';
        for (let i = 0; i < 45; i++) {
            const x = w * (0.16 + Math.random() * 0.70);
            const y = h * Math.random();
            const r = 6 + Math.random() * 16;
            const wisp = ctx.createRadialGradient(x, y, 0, x, y, r);
            wisp.addColorStop(0, 'rgba(255,255,255,0.27)');
            wisp.addColorStop(1, 'rgba(255,255,255,0)');
            ctx.fillStyle = wisp;
            ctx.fillRect(x - r, y - r, r * 2, r * 2);
        }
    });
    const steamOptions = { map: steamTexture, transparent: true, depthWrite: false, side: THREE.DoubleSide };
    const aromaCore = flat('#f0f8ff', { ...steamOptions, opacity: 0.63 });
    const aromaGold = flat('#ffe3b7', { ...steamOptions, opacity: 0.38 });
    const aromaSoft = flat('#f5f4ff', { ...steamOptions, opacity: 0.28 });
    const aromaStrips = [];
    [[0.12, 0.27, -0.08, 2.45, 0.17, 0.034, 0.22, aromaCore, 0.0],
     [0.14, 0.27, -0.07, 2.1, 0.13, 0.03, 0.18, aromaCore, 1.7],
     [0.1, 0.27, -0.09, 1.8, 0.11, 0.028, 0.16, aromaCore, 3.3],
     [0.12, 0.26, -0.08, 2.85, 0.25, 0.07, 0.42, aromaSoft, 0.8],
     [0.13, 0.26, -0.08, 2.4, 0.2, 0.06, 0.36, aromaSoft, 2.6],
     [0.02, 0.16, 0.24, 1.7, 0.14, 0.03, 0.2, aromaGold, 4.4],
     [-0.42, 0.15, 0.1, 1.3, 0.1, 0.026, 0.16, aromaGold, 5.6]]
        .forEach(([x, y, z, h, curl, w0, w1, mat, ph]) => {
            const pts = curve2([[x, y, z], [x + curl, y + h * 0.28, z], [x - curl * 1.25, y + h * 0.55, z],
                [x + curl * 0.95, y + h * 0.8, z], [x - curl * 0.45, y + h, z]], 26);
            const mesh = strip(pts, (t) => w0 + w1 * t * 0.72, mat);
            mesh.renderOrder = 30;
            mesh.userData = { baseY: y, phase: ph };
            table.add(mesh);
            aromaStrips.push(mesh);
        });
    const aromaGlow = glow(table, 0xffd38c, 1.5, 0.26, 0.12, 0.85, -0.04);
    const aromaGlow2 = glow(table, 0xffe9bd, 2.6, 0.14, 0.12, 1.5, -0.04);
    lathe(table, -0.1, 0.05, 0.02, [[0.0, 0], [0.08, 0.01], [0.1, 0.03], [0.09, 0.035]], flat('#c8b89a'), 16);
    [[-0.14, 0.065, 0.0], [-0.04, 0.065, 0.04], [-0.09, 0.065, 0.06]].forEach(([fx, fy, fz], i) =>
        blob(table, fx, fy, fz, 0.035, 0.035, 0.035, flat(i === 1 ? '#d98a52' : '#c96a3a'), 10));

    const leftP = group(core, -1.43, -1.27, 1.38);
    leftP.rotation.y = 0.07;
    const leftFig = kit.figure({
        layers: [{
            color: 'bixi-tea-left.webp', depth: 'bixi-tea-left-depth.webp', amp: 0.24, aspect: 1.5,
            idleMotion: {
                head: [0.492, 0.81, 0.148, 0.216], chest: [0.467, 0.62, 0.245, 0.25], hands: [0.610, 0.735, 0.156, 0.274],
                cloth: { hem: [0.267, 0.134, 0.256, 0.117], sleeves: [[0.305, 0.404, 0.104, 0.229], [0.685, 0.488, 0.081, 0.151]] }
            }
        }],
        width: 2.65, sway: 0.014, swayFreq: 0.6, breath: 0.008,
        lightDir: [0.3, 0.5, 0.8], lightColor: '#fff0db', lightIntensity: 0.61, ambient: 0.91,
        rim: '#e8f4ff', rimAmt: 0.16, order: 20
    });
    leftFig.group.position.y = leftFig.height * 0.49;
    leftP.add(leftFig.group);

    const rightP = group(core, 1.46, -1.27, 1.37);
    rightP.rotation.y = -0.08;
    const rightFig = kit.figure({
        layers: [{
            color: 'bixi-tea-right.webp', depth: 'bixi-tea-right-depth.webp', amp: 0.24, aspect: 1.5,
            idleMotion: {
                head: [0.533, 0.785, 0.172, 0.215], chest: [0.553, 0.56, 0.233, 0.25], hands: [0.390, 0.563, 0.147, 0.254],
                cloth: { hem: [0.752, 0.113, 0.223, 0.122], sleeves: [[0.389, 0.351, 0.079, 0.136], [0.678, 0.389, 0.124, 0.191]] }
            }
        }],
        width: 2.68, sway: 0.013, swayFreq: 0.55, breath: 0.007,
        lightDir: [-0.3, 0.5, 0.8], lightColor: '#fff0db', lightIntensity: 0.61, ambient: 0.91,
        rim: '#e8f4ff', rimAmt: 0.16, order: 20
    });
    rightFig.group.position.y = rightFig.height * 0.49;
    rightP.add(rightFig.group);

    const snow = makeFalling({
        count: lowPower ? 320 : 640, yMin: -1.4, ySpan: 6.4, spreadX: 7, centerX: 0.2,
        zMin: -5, zSpan: 9, colors: ['#ffffff', '#e8f4ff'], size: 3.0, opacity: 0.6,
        speedMin: 0.4, speedMax: 1.0, swayX: 0.55, swayZ: 0.2, fall: 1
    });
    core.add(snow.points);

    const frameTex = makeTexture(1280, 800, (c, w, h) => {
        c.clearRect(0, 0, w, h);
        vignetteAlpha(c, w, h, 1.0, 0.9);
        const upper = c.createLinearGradient(0, 0, 0, h * 0.16);
        upper.addColorStop(0, 'rgba(8,12,20,0.8)');
        upper.addColorStop(1, 'transparent');
        c.fillStyle = upper;
        c.fillRect(0, 0, w, h * 0.16);
    });
    core.add(screenLayer(frameTex, { opacity: 0.96, order: 70 }));

    const look = {
        bg: 0xcfe3f2, fog: 0xd7e8f4, fogDensity: 0.004,
        hemiSky: 0xdfeefb, hemiGround: 0x9ab6cc, hemiIntensity: 0.9,
        moonColor: 0xf2fbff, moonIntensity: 1.2,
        fillColor: 0xbfe0f5, fillIntensity: 0.6,
        exposure: 1.0
    };

    let enterE = 1;
    let lampPulse = 0;
    let snowDrop = 0;
    let steamBoost = 0;
    let time = 0;

    function activate() {
        lampPulse = 0;
        snowDrop = 0;
        steamBoost = 0;
        iceUniforms.uFlash.value = 0;
        iceUniforms.uRipple.value.w = 0;
    }

    function enter(p) { enterE = p; }
    function triggerLamp() {
        lampPulse = 1;
        iceUniforms.uFlash.value = Math.max(iceUniforms.uFlash.value, 0.9);
        snowDrop = Math.max(snowDrop, 0.7);
    }
    const ripplePoint = new THREE.Vector3();
    function triggerWater() {
        const point = core.localToWorld(ripplePoint.set(0.5 + (Math.random() - 0.5) * 5.2, -1.49, -1.6 + Math.random() * 4.9));
        iceUniforms.uRipple.value.set(point.x, point.z, time, 1);
        snowDrop = Math.max(snowDrop, 0.45);
    }
    function triggerBamboo() { snowDrop = 1; }
    function triggerCup() {
        steamBoost = 1;
        leftFig.impulse(1);
        rightFig.impulse(1);
    }


    function update(dt, t) {
        core.position.x = window.innerWidth / Math.max(1, window.innerHeight) < 0.8 ? -0.15 : -0.46;
        teaBanner.update(t);
        time = t;
        const ent = easeOut(enterE);
        backdrop.uniforms.uTime.value = t;
        iceUniforms.uTime.value = t;
        snow.uniforms.uTime.value = t;
        const leftSip = Math.pow(0.5 + 0.5 * Math.sin(t * 0.76 + 0.4), 5);
        const rightLift = Math.pow(0.5 + 0.5 * Math.sin(t * 0.69 + 3.2), 4);
        const leftBreath = Math.sin(t * 1.72 + 0.62) * 0.027;
        const rightBreath = Math.sin(t * 1.52 + 2.15) * 0.024;
        leftFig.setIdlePose(0, -leftSip * 0.068 + Math.sin(t * 0.91) * 0.018, leftBreath, -leftSip * 0.035, leftSip * 0.052 + leftBreath * 0.25);
        rightFig.setIdlePose(0, rightLift * 0.079 + Math.sin(t * 0.84 + 0.75) * 0.028, rightBreath, rightLift * 0.039, rightLift * 0.099 + rightBreath * 0.25);
        leftFig.setClothWind(0, 0.033 + 0.017 * Math.sin(t * 0.43 + 0.56));
        rightFig.setClothWind(0, 0.034 + 0.018 * Math.sin(t * 0.38 + 2.3));
        leftP.rotation.z = -leftSip * 0.021;
        rightP.rotation.z = rightLift * 0.018;
        leftFig.update(dt, t);
        rightFig.update(dt, t);
        lampPulse *= Math.exp(-dt * 2.2);
        snowDrop *= Math.exp(-dt * 1.4);
        steamBoost *= Math.exp(-dt * 0.55);
        iceUniforms.uFlash.value *= Math.exp(-dt * 1.6);

        const breathe = 0.92 + 0.08 * Math.sin(t * 0.9);
        lampGlow.material.opacity = (0.5 + 0.1 * Math.sin(t * 1.6) + lampPulse * 0.42) * breathe * (0.35 + 0.65 * ent);
        lampGlow2.material.opacity = (0.16 + lampPulse * 0.22) * (0.35 + 0.65 * ent);
        lampGlow.scale.setScalar(2.2 + lampPulse * 0.9 + Math.sin(t * 1.3) * 0.04);
        materials.paperUniforms.uTime.value = t;
        materials.paperUniforms.uLight.value = lampPulse;
        lampPivot.rotation.z = Math.sin(t * 0.62) * 0.035 + Math.sin(t * 0.31 + 1.2) * 0.018;
        lampBody.rotation.y = Math.sin(t * 0.4) * 0.12;

        bambooGroup.rotation.z = Math.sin(t * 0.55) * 0.01 + snowDrop * Math.sin(t * 9) * 0.012;
        snow.uniforms.uOpacity.value = lerp(0.45, 0.9, clamp01(snowDrop * 1.4)) * (0.4 + 0.6 * ent);
        snow.uniforms.uBoost.value = 1 + snowDrop * 1.8;

        aromaStrips.forEach((s) => {
            const u = s.userData;
            const sy = 1 + steamBoost * 0.2 + Math.sin(t * 0.5 + u.phase) * 0.05;
            s.scale.y = sy;
            s.position.x = Math.sin(t * 0.55 + u.phase) * 0.06;
            s.position.y = u.baseY * (1 - sy);
        });
        aromaCore.opacity = 0.52 + steamBoost * 0.25 + Math.sin(t * 0.7) * 0.05;
        aromaGold.opacity = 0.34 + steamBoost * 0.19 + Math.sin(t * 0.6 + 1.4) * 0.05;
        aromaSoft.opacity = 0.24 + steamBoost * 0.18 + Math.sin(t * 0.45 + 2.3) * 0.04;
        aromaGlow.material.opacity = (0.24 + steamBoost * 0.3 + Math.sin(t * 0.8) * 0.04) * (0.4 + 0.6 * ent);
        aromaGlow2.material.opacity = (0.13 + steamBoost * 0.2 + Math.sin(t * 0.55 + 0.9) * 0.03) * (0.4 + 0.6 * ent);
    }

    return {
        group: g0, look, update, activate, enter, place, actions: [triggerLamp, triggerCup, triggerWater, triggerBamboo],
        sky: { zenith: '#8fb6d6', horizon: '#e9f4fb' },
        mist: { flash: 0.95, flashWidth: 0.26, tintMix: 0.35, spark: 1.1 },
        dive: { depth: 1.0, drop: 0.05, side: 0, roll: 0 },
        distWide: 1.0, distNarrow: 1.24, targetWide: 1.35, targetNarrow: 0.55
    };
}
