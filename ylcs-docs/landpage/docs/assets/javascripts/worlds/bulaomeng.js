export function createBulaomengWorld(c) {
    const { kit, THREE, lowPower, makeTexture, TAU, easeOut, flat, add, group, blob, curve2, strip, screenLayer, makeFalling, makeBackdrop, glow } = c;
    const g0 = new THREE.Group();
    g0.position.set(0, 1.95, 0);
    const narrow = window.innerWidth / Math.max(1, window.innerHeight) < 0.85;
    const core = group(g0, narrow ? 0.42 : -0.2, -0.18, 0);
    core.scale.setScalar(1.34);
    const xs = narrow ? 0.55 : 1;

    const backdrop = makeBackdrop({
        top: '#11152e', mid: '#202449', bottom: '#352c5e', accent: '#ff9a3c',
        seed: 15.4, cloud: 0.4, vignette: 0.5, horizonY: 0.06
    });
    g0.add(backdrop.mesh);
    const post = flat('#34322a');
    const postTrim = flat('#5b5134');
    for (const [x, z, tilt, height] of [[-5.4, -1.1, -0.23, 5.8], [-2.5, -5.9, 0.27, 6.3],
        [2.1, -6.2, 0.37, 6.7], [5.6, -1.9, 0.29, 6.4]]) {
        const upright = group(core, x * xs, -3.05, z);
        upright.rotation.z = tilt;
        add(new THREE.Mesh(new THREE.BoxGeometry(0.20, height, 0.24), post), upright, 0, height / 2, 0);
        add(new THREE.Mesh(new THREE.BoxGeometry(0.49, 0.12, 0.28), postTrim), upright, 0, height - 0.12, 0.015);
        add(new THREE.Mesh(new THREE.BoxGeometry(0.36, 0.11, 0.26), postTrim), upright, 0, height + 0.04, 0.015);
        const arm = add(new THREE.Mesh(new THREE.BoxGeometry(0.62, 0.085, 0.11), postTrim), upright, -0.15, height - 0.39, 0.025);
        arm.rotation.z = 0.23;
    }

    const warmGlow = glow(g0, 0xff9a3c, 9, 0.16, -2.6, -1.8, 3.2);
    warmGlow.scale.set(11, 7, 1);

    function makeChain(ctrl, color, size, phaseSeed, scatter, res) {
        const pts = curve2(ctrl, res);
        const positions = [];
        const phases = [];
        pts.forEach((p, i) => {
            for (let k = 0; k < 2; k++) {
                positions.push(p[0] + (k ? 0.06 : 0), p[1] + (k ? -0.07 : 0), p[2]);
                phases.push(i / pts.length + (k ? 0.5 : 0));
            }
        });
        for (let i = 0; i < scatter[3]; i++) {
            const p = pts[Math.floor(Math.random() * pts.length)];
            positions.push(p[0] + (Math.random() - 0.5) * scatter[0], p[1] + (Math.random() - 0.5) * scatter[1], p[2] + (Math.random() - 0.5) * scatter[2]);
            phases.push(Math.random());
        }
        const geo = new THREE.BufferGeometry();
        geo.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
        geo.setAttribute('aPhase', new THREE.Float32BufferAttribute(phases, 1));
        const uniforms = {
            uTime: { value: 0 },
            uColor: { value: new THREE.Color(color) },
            uSize: { value: size },
            uPulse: { value: 0 },
            uSeed: { value: phaseSeed }
        };
        const mat = new THREE.ShaderMaterial({
            transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, fog: false,
            uniforms,
            vertexShader:  `
                uniform float uTime; uniform float uSize; uniform float uPulse; uniform float uSeed;
                attribute float aPhase;
                varying float vTw;
                varying float vFar;
                void main() {
                    vec4 mv = modelViewMatrix * vec4(position, 1.0);
                    gl_Position = projectionMatrix * mv;
                    float dist = max(1.0, -mv.z);
                    float tw = 0.55 + 0.45 * sin(uTime * 2.4 + aPhase * 24.0 + uSeed);
                    float wave = sin(uTime * 5.0 - aPhase * 20.0) * 0.5 + 0.5;
                    vTw = tw * (0.55 + 0.45 * wave) + uPulse * (0.5 + 0.6 * wave);
                    vFar = clamp((dist - 11.0) / 18.0, 0.0, 1.0);
                    gl_PointSize = max(1.2, uSize * (13.0 / dist) * (0.65 + 0.75 * vTw));
                }
            `,
            fragmentShader:  `
                uniform vec3 uColor;
                varying float vTw;
                varying float vFar;
                void main() {
                    vec2 c = gl_PointCoord - vec2(0.5);
                    float d = dot(c, c);
                    if (d > 0.25) discard;
                    float core = smoothstep(0.25, 0.0, d);
                    gl_FragColor = vec4(uColor * (1.0 + vTw * 0.8), core * min(1.0, 0.3 + vTw * 0.9) * (1.0 - 0.62 * vFar));
                    #include <colorspace_fragment>
                }
            `
        });
        const points = new THREE.Points(geo, mat);
        points.frustumCulled = false;
        return { points, uniforms, size };
    }
    const chains = [
        makeChain([[-6.5, 3.4, -1.5], [-2.5, 2.6, -0.8], [1.6, 2.9, -0.6], [5.6, 3.6, -1.2]], '#ffe8b0', 6.4, 0.3, [12, 5, 2, 40], 46),
        makeChain([[-6.0, 1.4, -1.2], [-2.2, 2.0, -0.6], [1.8, 1.9, -0.5], [5.4, 1.2, -1.0]], '#ffe0a0', 5.6, 1.7, [12, 5, 2, 40], 46),
        makeChain([[-5.4, 4.4, -1.8], [-1.2, 3.6, -1.0], [2.6, 4.0, -0.9], [5.8, 4.8, -1.4]], '#ffd890', 5.0, 3.1, [12, 5, 2, 40], 46),
        makeChain([[4.8, -3.05, 0.9], [2.6, -3.1, -0.9], [0.9, -3.1, -3.6], [-0.5, -3.05, -7.5], [-1.4, -3.0, -12.0], [-1.9, -2.95, -17.0]], '#ffd27a', 8.4, 4.4, [1.5, 0.3, 1.6, 70], 96),
        makeChain([[-5.2, -3.05, 0.7], [-3.2, -3.1, -1.0], [-1.5, -3.1, -3.8], [-0.3, -3.05, -7.6], [0.5, -3.0, -12.0], [0.9, -2.95, -17.0]], '#ffc46a', 7.8, 5.6, [1.5, 0.3, 1.6, 70], 96)
    ];
    chains.forEach((ch) => core.add(ch.points));

    const redThread = strip(curve2([[4.8, 3.6, -0.5], [2.6, 2.6, -0.4], [0.4, 1.9, -0.3], [-2.0, 1.6, -0.2]], 24),
        (t) => 0.012 * (0.5 + 0.8 * Math.sin(t * Math.PI)), flat('#d8483f', { transparent: true, opacity: 0.7, depthWrite: false }));
    redThread.renderOrder = 4;
    core.add(redThread);

    function paperMaterial(hot, paper, opacity, seams) {
        return new THREE.ShaderMaterial({
            transparent: true, depthWrite: false, side: THREE.DoubleSide, fog: false,
            uniforms: {
                uHot: { value: new THREE.Color(hot) },
                uPaper: { value: new THREE.Color(paper) },
                uGlow: { value: 1 },
                uOpacity: { value: opacity },
                uSeams: { value: seams }
            },
            vertexShader:  `
                varying vec2 vUv;
                varying vec3 vN;
                varying vec3 vV;
                varying vec3 vLocal;
                varying vec3 vFace;
                void main() {
                    vUv = uv;
                    vLocal = position - vec3(0.0, 0.53, 0.0);
                    vFace = normal;
                    vec4 mv = modelViewMatrix * vec4(position, 1.0);
                    vV = -mv.xyz;
                    vN = normalMatrix * normal;
                    gl_Position = projectionMatrix * mv;
                }
            `,
            fragmentShader:  `
                uniform vec3 uHot;
                uniform vec3 uPaper;
                uniform float uGlow;
                uniform float uOpacity;
                uniform float uSeams;
                varying vec2 vUv;
                varying vec3 vN;
                varying vec3 vV;
                varying vec3 vLocal;
                varying vec3 vFace;
                void main() {
                    float facing = abs(dot(normalize(vN), normalize(vV)));
                    float body = pow(facing, 0.7);
                    float low = exp(-vUv.y * 2.4);
                    float s = abs(fract(vUv.x * uSeams + 0.5) - 0.5);
                    float seam = 1.0 - 0.27 * (1.0 - smoothstep(0.0, 0.05, s)) * step(0.5, uSeams);
                    float fibre = sin(vUv.y * 307.0) * sin(vUv.x * 177.0 + vUv.y * 89.0);
                    float ring = 0.84 + 0.16 * smoothstep(0.0, 0.045, abs(fract(vUv.y * 9.0 + 0.5) - 0.5));
                    vec3 col = uPaper * (0.19 + 0.43 * body) * seam * ring * (0.98 + 0.035 * fibre);
                    col += uHot * (low * 0.64 + 0.19 * body) * uGlow;
                    if (uSeams > 0.5) {
                        vec3 face = normalize(vFace);
                        float inset = length(vLocal - face * dot(vLocal, face));
                        float inner = 1.0 - smoothstep(0.163, 0.201, inset);
                        float rim = smoothstep(0.174, 0.184, inset) * (1.0 - smoothstep(0.189, 0.200, inset));
                        float painted = pow(0.5 + 0.5 * sin(vLocal.x * 43.0 + vLocal.y * 33.0 + vLocal.z * 39.0), 7.0);
                        vec3 frame = mix(vec3(0.18, 0.155, 0.095), vec3(0.37, 0.19, 0.09), painted * 0.48);
                        col = mix(frame + col * 0.25, col * (0.94 + 0.06 * painted), inner) + vec3(0.22, 0.14, 0.067) * rim;
                    }
                    gl_FragColor = vec4(col, uOpacity * (0.72 + 0.28 * facing));
                    #include <colorspace_fragment>
                }
            `
        });
    }

    const shellGeo = new THREE.DodecahedronGeometry(0.405);
    shellGeo.rotateY(0.30);
    shellGeo.translate(0, 0.53, 0);
    const cageEdges = new THREE.EdgesGeometry(shellGeo, 13);
    const cagePositions = cageEdges.attributes.position;
    const cageBar = new THREE.CylinderGeometry(1, 1, 1, 5);
    const cageMetal = new THREE.MeshPhongMaterial({ color: '#998761', emissive: '#64492d', shininess: 28 });
    const cageAccent = new THREE.MeshPhongMaterial({ color: '#b08c62', emissive: '#755234', shininess: 24 });
    const cageTransforms = [];
    const cageFrom = new THREE.Vector3();
    const cageTo = new THREE.Vector3();
    const cageAxis = new THREE.Vector3(0, 1, 0);
    for (let i = 0; i < cagePositions.count; i += 2) {
        cageFrom.fromBufferAttribute(cagePositions, i);
        cageTo.fromBufferAttribute(cagePositions, i + 1);
        const bar = new THREE.Object3D();
        bar.position.copy(cageFrom).lerp(cageTo, 0.5);
        bar.scale.set(0.012, cageTo.distanceTo(cageFrom) + 0.009, 0.012);
        bar.quaternion.setFromUnitVectors(cageAxis, cageTo.sub(cageFrom).normalize());
        bar.updateMatrix();
        cageTransforms.push(bar.matrix);
    }
    const rimGeo = new THREE.TorusGeometry(0.2, 0.011, 6, lowPower ? 20 : 32);
    const rimMat = flat('#3a1c12', { transparent: true, depthWrite: false });
    const flameMat = flat('#fff3cc', { transparent: true, depthWrite: false });
    const petalGeo = strip(curve2([[0, 0, 0.04], [0, 0.18, 0.26], [0, 0.5, 0.42], [0, 0.82, 0.34], [0, 1.0, 0.12]], 14),
        (t) => 0.3 * Math.pow(Math.sin(Math.PI * Math.min(1, t * 0.88 + 0.08)), 0.6), rimMat).geometry;

    const lanterns = [];

    function makeSky(x, y, z, sc, speed, index, hanging = false) {
        const order = z > 0.35 ? 32 : 6;
        const L = group(core, x, y, z);
        const body = group(L, 0, 0, 0);
        body.scale.setScalar(sc);
        const mat = paperMaterial(index % 2 ? '#ffd9a0' : '#ffe2b4', index % 3 ? '#ff9a4d' : '#ff7d48', 0.88, 8);
        const shell = add(new THREE.Mesh(shellGeo, mat), body, 0, 0, 0);
        shell.renderOrder = order;
        shell.scale.set(0.94, 0.94, 0.94);
        shell.position.y = 0.03;
        const cage = new THREE.InstancedMesh(cageBar, index % 3 ? cageMetal : cageAccent, cageTransforms.length);
        cageTransforms.forEach((matrix, i) => cage.setMatrixAt(i, matrix));
        body.add(cage);
        const rim = add(new THREE.Mesh(rimGeo, rimMat.clone()), body, 0, 0.166, 0);
        rim.rotation.x = Math.PI / 2;
        rim.scale.setScalar(0.64);
        rim.renderOrder = order + 1;
        const tassel = group(body, 0, 0.14, 0);
        for (let i = 0; i < 7; i++) {
            const a = i * TAU / 7;
            const x = Math.cos(a) * 0.054;
            const z = Math.sin(a) * 0.054;
            tassel.add(strip(curve2([[x, 0, z], [x * 1.1, -0.13, z], [x * 1.6 - 0.04, -0.27 - (i % 3) * 0.035, z]], 6),
                0.009, flat(i % 2 ? '#9b5131' : '#b07843', { side: THREE.DoubleSide })));
        }
        const flame = blob(body, 0, 0.34, 0, 0.05, 0.1, 0.05, flameMat.clone(), 10);
        flame.renderOrder = order + 1;
        const heart = glow(body, 0xffd98a, 0.95, 0.5, 0, 0.24, 0);
        heart.renderOrder = order + 2;
        const halo = glow(L, 0xffb45a, sc * 3.0, 0.32, 0, sc * 0.45, 0);
        halo.renderOrder = order + 3;
        lanterns.push({
            L, mat, rim, flame, heart, halo, tassel, x, y, sc, speed, rise: !hanging, fs: 0.05,
            phase: index * 1.3, spin: (index % 2 ? 1 : -1) * (0.12 + (index % 3) * 0.04),
            bob: hanging ? 0.009 : 0.07, drift: hanging ? 0.022 : 0.16, tilt: 0.07
        });
    }

    function makeLotus(x, z, sc, index) {
        const order = z > 0.35 ? 32 : 6;
        const L = group(core, x, -3.1, z);
        const flower = group(L, 0, 0, 0);
        flower.scale.setScalar(sc);
        const mat = paperMaterial('#ffe2a8', index % 2 ? '#ff8f6b' : '#ff9d7c', 0.9, 0);
        const outerN = lowPower ? 6 : 9;
        for (let k = 0; k < outerN; k++) {
            const piv = group(flower, 0, 0, 0);
            piv.rotation.y = (k / outerN) * TAU + index * 0.3;
            const p = add(new THREE.Mesh(petalGeo, mat), piv, 0, 0, 0);
            p.rotation.x = 0.78;
            p.renderOrder = order;
        }
        const innerN = lowPower ? 4 : 6;
        for (let k = 0; k < innerN; k++) {
            const piv = group(flower, 0, 0, 0);
            piv.rotation.y = (k / innerN) * TAU + 0.4 + index * 0.2;
            const p = add(new THREE.Mesh(petalGeo, mat), piv, 0, 0, 0);
            p.scale.setScalar(0.62);
            p.rotation.x = 0.42;
            p.renderOrder = order;
        }
        const flame = blob(flower, 0, 0.14, 0, 0.07, 0.13, 0.07, flameMat, 10);
        flame.renderOrder = order + 1;
        const heart = glow(flower, 0xffd98a, 1.05, 0.5, 0, 0.22, 0);
        heart.renderOrder = order + 2;
        const halo = glow(L, 0xffb45a, sc * 3.2, 0.3, 0, sc * 0.12, 0);
        halo.renderOrder = order + 3;
        lanterns.push({
            L, mat, flame, heart, halo, x, y: -3.1, sc, speed: 0, rise: false, fs: 0.07,
            phase: index * 1.3, spin: (index % 2 ? 1 : -1) * 0.08,
            bob: 0.03, drift: 0.08, tilt: 0.03
        });
    }

    const skySpecs = [
        [2.9, 0.6, 1.5, 0.95, 0.1], [3.9, 2.6, 1.1, 0.9, 0.13], [1.5, 3.9, 1.7, 0.82, 0.09],
        [-3.9, 1.4, -0.8, 0.95, 0.11], [0.9, 0.9, -1.2, 0.85, 0.12], [-0.1, 3.0, -1.6, 0.8, 0.1],
        [2.3, 2.8, -0.9, 0.9, 0.14], [-2.4, 2.2, -2.0, 0.75, 0.11], [-5.0, 3.4, -1.4, 0.85, 0.12],
        [-1.2, 0.4, -3.4, 0.62, 0.1], [1.4, 1.8, -4.2, 0.58, 0.12], [-3.2, 2.8, -5.0, 0.55, 0.11],
        [3.4, 3.6, -4.6, 0.55, 0.13], [0.2, 4.2, -6.2, 0.5, 0.1], [-1.9, 4.8, -7.4, 0.46, 0.12],
        [2.2, 5.2, -8.2, 0.44, 0.11], [-0.4, 1.2, -9.5, 0.42, 0.1]
    ];
    const lotusSpecs = [
        [2.4, 0.8, 0.85], [-4.4, 0.5, 0.8], [0.7, -0.9, 0.72], [-1.5, -2.4, 0.62],
        [3.8, -1.8, 0.66], [-3.4, -3.6, 0.52], [1.6, -4.6, 0.48], [-0.6, -6.4, 0.42],
        [2.6, -7.8, 0.38], [-2.2, -9.6, 0.34]
    ];
    skySpecs.forEach(([x, y, z, sc, speed], i) => makeSky(x * xs, y, z, sc, speed, i));
    lotusSpecs.forEach(([x, z, sc], i) => makeLotus(x * xs, z, sc, skySpecs.length + i));
    [[-3.5, 0.46, -0.5, 0.9], [1.0, 1.35, -0.9, 0.8], [3.3, 0.2, -2.0, 0.64]].forEach(([x, y, z, size], i) => {
        const lx = x * xs;
        core.add(strip(curve2([[lx + 0.82, y + 2.3, z], [lx + 0.27, y + 1.42, z], [lx, y + size * 0.89, z]], 13),
            0.008, flat('#9b805f', { side: THREE.DoubleSide })));
        makeSky(lx, y, z, size, 0, 27 + i, true);
    });

    const girlX = narrow ? 0.79 : 1.36;
    const girlY = -3.03;
    const girl = group(core, girlX, girlY, 0.35);
    const girlScale = narrow ? 0.86 : 1;
    girl.scale.set(-girlScale, girlScale, girlScale);
    const girlFig = kit.figure({
        layers: [
            {
                color: 'bulaomeng-open-palms.webp', depth: 'bulaomeng-depth.webp', amp: 0.12, aspect: 654 / 896, sceneLight: '#ffbb67',
                idleMotion: {
                    head: [0.477, 0.829, 0.143, 0.119],
                    cloth: { hem: [0.5, 0.11, 0.34, 0.139], sleeves: [[0.396, 0.464, 0.066, 0.120], [0.663, 0.469, 0.063, 0.110]] }
                },
                gesture: {
                    garment: 'bulaomeng-fixed-sleeves.webp',
                    mask: 'bulaomeng-hand-matte.webp',
                    pivots: [302 / 654, 1 - 363 / 896, 420 / 654, 1 - 365 / 896],
                    angles: [-0.28, 0.19]
                }
            }
        ],
        width: 3.4, segments: 160, sway: 0.008, swayFreq: 0.48, breath: 0.004,
        tint: '#e9dbed', rim: '#efa973', rimAmt: 0.24,
        lightDir: [-0.48, 0.24, 0.76], lightColor: '#fbd19e', lightIntensity: 0.41, ambient: 0.61
    });
    girlFig.group.position.set(0, 2.1106, 0);
    girl.add(girlFig.group);

    const hands = group(girl, 0.38, 3.07, 0.19);
    const handGlow = glow(hands, 0xffd27a, 1.05, 0.3, 0, 0.08, 0.02);
    const warmLight = new THREE.Color('#ffd9a0');

    const handWorld = new THREE.Vector3();
    const lightOrigin = new THREE.Vector2(girlX - 0.3 * girlScale, girl.position.z + 0.13);
    const waterLights = [0, 3, 5, 17, 19, 24, 27, 28].map(index => lanterns[index]);
    const riverCenterZ = -16;
    const floorUniforms = {
        uTime: { value: 0 },
        uWaveAge: { value: -1 },
        uSource: { value: lightOrigin },
        uCenterZ: { value: riverCenterZ },
        uLights: { value: waterLights.map(() => new THREE.Vector4()) }
    };
    const river = add(new THREE.Mesh(new THREE.PlaneGeometry(52, 54), new THREE.ShaderMaterial({
        transparent: true,
        depthWrite: false,
        uniforms: floorUniforms,
        vertexShader: `
            uniform float uCenterZ;
            varying vec2 vGround;
            void main() {
                vGround = vec2(position.x, uCenterZ - position.y);
                gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
            }
        `,
        fragmentShader: `
            uniform float uTime;
            uniform float uWaveAge;
            uniform vec2 uSource;
            uniform vec4 uLights[8];
            varying vec2 vGround;
            void main() {
                vec2 p = vGround;
                float distanceFromHands = length(p - uSource);
                float wavefront = distanceFromHands - uWaveAge * 2.45;
                float ring = exp(-abs(wavefront) * 3.3) * exp(-max(0.0, uWaveAge) * 0.62) * step(0.0, uWaveAge);
                float finePhase = p.y * 22.0 + sin(p.x * 5.5 + p.y * 0.7 + uTime * 0.5) * 1.65 - uTime * 1.8;
                float broadPhase = p.y * 5.1 + sin(p.x * 1.9 + p.y * 0.4) * 1.7 - uTime * 0.7;
                float ripple = 0.5 + 0.5 * sin(finePhase) * (1.0 - smoothstep(0.55, 2.4, fwidth(finePhase)));
                float swell = 0.5 + 0.5 * sin(broadPhase) * (1.0 - smoothstep(0.65, 2.7, fwidth(broadPhase)));
                float depth = max(0.0, -p.y);
                float mist = smoothstep(2.0, 34.0, depth);
                vec3 color = mix(vec3(0.044, 0.036, 0.103), vec3(0.122, 0.092, 0.171), mist);
                color += vec3(0.035, 0.034, 0.060) * (0.34 * ripple + 0.66 * swell) * (1.0 - 0.7 * mist);
                float reflection = 0.0;
                for (int i = 0; i < 8; i++) {
                    vec2 d = p - uLights[i].xy;
                    d.x += (ripple - 0.5) * (0.15 + abs(d.y) * 0.05 + ring * 0.2);
                    reflection += exp(-d.x * d.x * uLights[i].w / (1.0 + 0.32 * abs(d.y)) - d.y * d.y * 0.28) * uLights[i].z;
                }
                color += vec3(0.68, 0.30, 0.095) * reflection * (0.18 + ripple * 0.35 + swell * 0.19);
                color += vec3(0.68, 0.30, 0.10) * ring * (0.18 + ripple * 0.34);

                float shoreEdge = 8.1 + 0.24 * depth + 1.65 * sin(p.y * 0.26) + 0.75 * sin(p.y * 0.63);
                float shore = smoothstep(0.0, 1.45, abs(p.x + sin(p.y * 0.17) * 2.7) - shoreEdge);
                float farBank = smoothstep(23.0, 26.5, depth + sin(p.x * 0.27) * 2.6 + sin(p.x * 0.7) * 0.7);
                vec3 bankColor = mix(vec3(0.021, 0.020, 0.054), vec3(0.091, 0.071, 0.126), mist);
                color = mix(color, bankColor, max(shore, farBank) * 0.89);
                vec2 hem = (p - uSource - vec2(0.26, -0.08)) / vec2(0.46, 0.28);
                color *= 1.0 - exp(-dot(hem, hem)) * 0.56;
                float edge = (1.0 - smoothstep(26.5, 42.0, depth)) * (1.0 - smoothstep(19.0, 25.9, abs(p.x)));
                gl_FragColor = vec4(color, edge * 0.97);
                #include <colorspace_fragment>
            }
        `
    })), core, 0, -3.11, riverCenterZ);
    river.rotation.x = -Math.PI / 2;
    river.renderOrder = 4;

    const hemLight = add(new THREE.Mesh(new THREE.PlaneGeometry(2.5, 1.28),
        flat('#e4a45c', { map: c.softGlow, transparent: true, opacity: 0.16, depthWrite: false })),
        core, girlX, -3.105, girl.position.z);
    hemLight.rotation.x = -Math.PI / 2;
    hemLight.renderOrder = 5;

    const hazeTex = makeTexture(1280, 800, (c2, w, h) => {
        c2.clearRect(0, 0, w, h);
        for (let y = h * 0.76; y < h; y++) {
            const t = (y - h * 0.76) / (h * 0.24);
            const a = Math.pow(t, 1.5) * 0.58;
            const half = w * 0.34 * (0.5 + 0.66 * t);
            const cx = w * 0.52;
            const grad = c2.createLinearGradient(cx - half, 0, cx + half, 0);
            grad.addColorStop(0, 'rgba(52,34,96,0)');
            grad.addColorStop(0.5, 'rgba(56,36,100,' + a.toFixed(3) + ')');
            grad.addColorStop(1, 'rgba(52,34,96,0)');
            c2.fillStyle = grad;
            c2.fillRect(cx - half, y, half * 2, 1.4);
        }
    });
    core.add(screenLayer(hazeTex, { opacity: 0.95, order: 71 }));

    const sparks = makeFalling({
        count: lowPower ? 160 : 340, yMin: -2.2, ySpan: 5.2, spreadX: 4.6, centerX: 0.2,
        zMin: -1.6, zSpan: 3.4, colors: ['#ffd27a', '#ff9a3c', '#ffe9b0'], size: 3.0, opacity: 0.8,
        speedMin: 0.18, speedMax: 0.55, swayX: 0.5, swayZ: 0.2, fall: -1, flicker: 0.5
    });
    core.add(sparks.points);
    const stars = makeFalling({
        count: lowPower ? 150 : 320, yMin: -2.4, ySpan: 6.2, spreadX: 6, centerX: 0,
        zMin: -4, zSpan: 2, colors: ['#cfd8ff', '#ffffff'], size: 2.2, opacity: 0.5,
        speedMin: 0.02, speedMax: 0.08, swayX: 0.12, swayZ: 0.08, fall: 1, flicker: 1
    });
    core.add(stars.points);

    const look = {
        bg: 0x0f0f3c, fog: 0x161347, fogDensity: 0.008,
        hemiSky: 0x6a6ad0, hemiGround: 0x2a1a40, hemiIntensity: 0.7,
        moonColor: 0xbcc8ff, moonIntensity: 0.8,
        fillColor: 0xff9a3c, fillIntensity: 0.5,
        exposure: 1.0
    };

    let enterE = 1;
    let lampAge = -1;
    let sparkTime = 0;
    let prayPulse = 0;
    let chainPulse = 0;
    const LIFT_END = 2.4;
    const RELEASE_START = 4.1;
    const RELEASE_END = 5.65;
    let prayerTime = 0;
    let waveAge = -1;

    function activate() {
        prayerTime = 0;
        prayPulse = 0;
        lampAge = -1;
        chainPulse = 0;
        waveAge = -1;
        chains.forEach((ch) => { ch.uniforms.uPulse.value = 0; });
    }

    function enter(p) { enterE = p; }
    function triggerLanterns() {
        lampAge = 0;
        chains.forEach((ch) => { ch.uniforms.uPulse.value = Math.max(ch.uniforms.uPulse.value, 0.5); });
        girlFig.impulse(1);
    }
    function lightPrayer() {
        prayPulse = 1;
        waveAge = 0;
        girlFig.impulse(0.28);
    }
    function triggerChain() { chainPulse = 1; chains.forEach((ch) => { ch.uniforms.uPulse.value = 1; }); }
    function triggerPray() { prayerTime = 1.12; }


    const RISE_MIN = -3.0;
    const RISE_SPAN = 5.6;

    function update(dt, t) {
        const ent = easeOut(enterE);
        if (lampAge >= 0) {
            lampAge += dt;
            if (lampAge >= 6) lampAge = -1;
        }
        const lampBurst = THREE.MathUtils.smoothstep(lampAge, 0, 0.68) *
            Math.exp(-Math.max(0, lampAge - 0.68) * 0.85) *
            (1 - THREE.MathUtils.smoothstep(lampAge, 4.5, 6));
        const previous = prayerTime;
        if (prayerTime > 0) prayerTime = Math.min(RELEASE_END, prayerTime + dt);
        if (previous < LIFT_END && prayerTime >= LIFT_END) lightPrayer();
        else if (waveAge >= 0) {
            waveAge += dt;
            if (waveAge > 5.7) waveAge = -1;
        }
        floorUniforms.uTime.value = t;
        floorUniforms.uWaveAge.value = waveAge;
        const clasp = THREE.MathUtils.smoothstep(prayerTime, 1.12, LIFT_END) *
            (1 - THREE.MathUtils.smoothstep(prayerTime, RELEASE_START, RELEASE_END));
        const bow = THREE.MathUtils.smoothstep(prayerTime, 2.15, 3.0) *
            (1 - THREE.MathUtils.smoothstep(prayerTime, 3.6, 4.9));
        backdrop.uniforms.uTime.value = t;
        stars.uniforms.uTime.value = t;
        chains.forEach((ch) => {
            ch.uniforms.uTime.value = t;
            ch.uniforms.uPulse.value *= Math.exp(-dt * 1.4);
            ch.uniforms.uSize.value = ch.size * (1 + chainPulse * 0.5);
        });
        prayPulse *= Math.exp(-dt * 1.2);
        chainPulse *= Math.exp(-dt * 1.6);
        sparkTime += dt * (1 + lampBurst * 1.2 + prayPulse * 0.55);
        sparks.uniforms.uTime.value = sparkTime;
        redThread.material.opacity = 0.62 + 0.38 * chainPulse;

        lanterns.forEach((l, i) => {
            const k = l.rise ? ((l.y + t * l.speed) % RISE_SPAN) / RISE_SPAN : 0.5;
            const fade = l.rise ? THREE.MathUtils.smoothstep(k, 0.025, 0.18) *
                (1 - THREE.MathUtils.smoothstep(k, 0.78, 0.975)) : 1;
            const distance = Math.hypot(l.x - lightOrigin.x, l.L.position.z - lightOrigin.y);
            const arrival = waveAge - distance / 2.45;
            const echoed = THREE.MathUtils.smoothstep(arrival, 0, 0.42) *
                Math.exp(-Math.max(0, arrival - 0.42) * 1.5) *
                (1 - THREE.MathUtils.smoothstep(waveAge, 4.7, 5.7));
            const lift = lampBurst * 0.34 + echoed * 0.27;
            l.L.position.y = (l.rise ? RISE_MIN + k * RISE_SPAN : l.y) + Math.sin(t * 0.5 + l.phase) * l.bob + lift * (l.rise ? 1 : 0.25);
            l.L.position.x = l.x + Math.sin(t * 0.32 + l.phase) * l.drift;
            l.L.rotation.y = t * l.spin + l.phase;
            l.L.rotation.z = Math.sin(t * 0.55 + l.phase * 1.4) * l.tilt;
            l.L.rotation.x = Math.sin(t * 0.43 + l.phase * 0.7) * l.tilt * 0.7;
            if (l.tassel) l.tassel.rotation.z = Math.sin(t * 1.85 + l.phase) * (0.13 + lampBurst * 0.28);
            const flick = 1 + Math.sin(t * 6.3 + l.phase * 3.1) * 0.07 + Math.sin(t * 11.7 + l.phase) * 0.05 + lampBurst * 0.3 + echoed * 0.56;
            const vis = fade * (0.4 + 0.6 * ent);
            l.mat.uniforms.uGlow.value = flick;
            l.mat.uniforms.uOpacity.value = 0.89 * vis;
            if (l.rim) {
                l.rim.material.opacity = vis;
                l.flame.material.opacity = vis;
            }
            l.flame.scale.set(l.fs * (0.9 + 0.15 * flick), l.fs * 1.9 * flick, l.fs * (0.9 + 0.15 * flick));
            l.heart.material.opacity = 0.5 * vis * flick;
            l.halo.material.opacity = (0.24 + lampBurst * 0.14 + echoed * 0.28) * vis;
            l.halo.scale.setScalar(l.sc * (3.0 + Math.sin(t * 1.6 + i) * 0.12));
        });

        const rest = 1 - THREE.MathUtils.smoothstep(clasp, 0.08, 0.72);
        const inhale = Math.sin(t * 1.39 + Math.sin(t * 0.29) * 0.34);
        const attention = Math.sin(t * 0.67 + 0.65);
        const handFlex = (0.5 + 0.5 * Math.sin(t * 0.79 + 0.4)) * 0.09 * rest;
        girl.rotation.set(bow * 0.045 + inhale * rest * 0.011, -bow * 0.065 + attention * rest * 0.021,
            Math.sin(t * 0.7) * 0.013 - bow * 0.038);
        girl.position.x = girlX + attention * 0.024 * rest;
        girl.position.y = girlY + inhale * 0.013 - bow * 0.065;
        girlFig.setIdlePose(0, attention * 0.054 * rest, 0, 0, 0);
        girlFig.setClothWind(0, (0.025 + 0.014 * Math.sin(t * 0.48 + 0.9)) * (0.65 + rest * 0.35));
        girlFig.setGesture(0, clasp, handFlex);
        girlFig.update(dt, t);
        girlFig.setGlow(0.018 + lampBurst * 0.035);
        girlFig.setLight(warmLight, 0.39 + lampBurst * 0.17);
        hands.position.x = 0.30;
        hands.position.y = 2.99 + clasp * 0.10;
        hands.rotation.z = Math.sin(t * 0.5) * 0.016;
        handGlow.material.opacity = (clasp * 0.20 + prayPulse * 0.53) * (0.4 + 0.6 * ent);
        handGlow.scale.setScalar(0.76 + prayPulse * 0.74 + Math.sin(t * 1.3) * 0.035);
        hands.getWorldPosition(handWorld);
        girlFig.setSceneLight(0, handWorld, clasp * 0.10 + prayPulse * 0.53);
        hemLight.material.opacity = 0.16 + clasp * 0.045 + prayPulse * 0.14;
        waterLights.forEach((l, i) => {
            const height = l.L.position.y + 3.1;
            const power = l.heart.material.opacity * l.sc * (0.72 / (1 + height * 0.45));
            floorUniforms.uLights.value[i].set(l.L.position.x, l.L.position.z + 0.14, power, l.rise ? 5.2 : 8.2);
        });

        sparks.uniforms.uOpacity.value = (0.6 + lampBurst * 0.3) * (0.4 + 0.6 * ent);
        warmGlow.material.opacity = (0.18 + 0.04 * Math.sin(t * 0.5) + lampBurst * 0.1);
    }

    return {
        group: g0, look, update, activate, enter, actions: [triggerPray, triggerLanterns, triggerChain],
        sky: { zenith: '#141444', horizon: '#3a2a72' },
        mist: { flash: 1.05, flashWidth: 0.3, tintMix: 0.6, spark: 1.6 },
        dive: { depth: 0.95, drop: 0.06, side: 0.15, roll: 0.02 },
        distWide: 1.0, distNarrow: 1.2, targetWide: 1.45, targetNarrow: 1.6
    };
}
