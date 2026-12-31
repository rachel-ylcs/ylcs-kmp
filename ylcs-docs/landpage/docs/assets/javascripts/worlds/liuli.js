import { createPorcelainPagoda } from './liuli-pagoda.js';
import { makeLiuliFracture, makeLiuliFractureMask } from './liuli-fracture.js';

export function createLiuliWorld(c) {
    const { kit, THREE, lowPower, basePath, makeTexture, TAU, easeOut, flat, group, screenLayer, vignetteAlpha, makeFalling, makeBackdrop, glow } = c;
    const g0 = new THREE.Group();
    g0.position.set(0, 1.95, 0);
    const stage = group(g0, 0.6, 0.7, 0);
    const core = group(stage, 0, 0, 0);

    const backdrop = makeBackdrop({
        top: '#101d32', mid: '#1d354d', bottom: '#47586b', accent: '#bfd8dd',
        seed: 3.4, cloud: 0.3, vignette: 0.32, horizonY: 0.02
    });
    g0.add(backdrop.mesh);

    const shoreTexture = new THREE.TextureLoader().load(basePath + 'liuli-moling-shore.webp');
    shoreTexture.colorSpace = THREE.SRGBColorSpace;
    const shore = screenLayer(shoreTexture, { order: -4 });
    shore.material.transparent = false;
    shore.material.uniforms.uTime = { value: 0 };
    shore.material.fragmentShader = `
        uniform sampler2D uMap;
        uniform float uTime;
        varying vec2 vUv;
        void main() {
            vec3 source = texture2D(uMap, vUv).rgb;
            float luma = dot(source, vec3(0.22, 0.69, 0.09));
            vec3 dusk = luma * vec3(1.17, 0.58, 1.02) + vec3(0.011, 0.004, 0.012);
            float drift = sin(vUv.x * 16.0 - uTime * 0.29) * 0.025 + sin(vUv.x * 32.0 + uTime * 0.21) * 0.009;
            float cloud = exp(-pow((vUv.y - 0.57 - drift) * 10.0, 2.0)) * (0.45 + 0.55 * smoothstep(0.12, 0.85, vUv.x));
            dusk += vec3(0.20, 0.046, 0.105) * cloud * (0.26 + luma * 0.95);
            float bank = 0.474 + sin(vUv.x * 18.0) * 0.008 - cos(vUv.x * 37.0) * 0.004;
            float lampCell = floor(vUv.x * 121.0);
            float kind = fract(sin(lampCell * 73.13) * 43758.54);
            float dx = abs(fract(vUv.x * 121.0) - 0.5);
            float windowLight = (1.0 - smoothstep(0.045, 0.20, dx))
                * (1.0 - smoothstep(0.0006, 0.0031, abs(vUv.y - bank - kind * 0.003)));
            float driftLight = exp(-dx * 14.0 - abs(vUv.y - bank + 0.008) * 119.0) * step(vUv.y, bank);
            dusk += vec3(0.93, 0.47, 0.17) * (windowLight * 0.46 + driftLight * 0.19)
                * step(0.58, kind) * smoothstep(0.11, 0.28, vUv.x) * (0.88 + 0.12 * sin(uTime * 0.67 + kind * 8.0));
            gl_FragColor = vec4(mix(source, dusk, 0.83), 1.0);
            #include <colorspace_fragment>
        }
    `;
    g0.add(shore);
    const { tower, height: towerHeight } = createPorcelainPagoda(THREE);
    tower.rotation.y = -0.15;
    const towerScene = new THREE.Scene();
    towerScene.add(tower, new THREE.HemisphereLight(0xb5d2e1, 0x56747a, 0.85));
    const towerLight = new THREE.DirectionalLight(0xcbdde9, 0.72);
    towerLight.position.set(-3, 6, 8);
    towerScene.add(towerLight);
    const halfHeight = towerHeight * 0.5;
    const towerCamera = new THREE.OrthographicCamera(-1.82, 1.82, halfHeight + 0.18, -halfHeight - 0.20, 0.1, 30);
    towerCamera.position.set(0, halfHeight, 12);
    towerCamera.lookAt(0, halfHeight, 0);
    const towerTarget = new THREE.WebGLRenderTarget(256, 486, { samples: lowPower ? 0 : 2 });
    const towerUniforms = {
        uMap: { value: towerTarget.texture },
        uRect: { value: new THREE.Vector4() },
        uTime: { value: 0 }
    };
    const distantTower = new THREE.Mesh(new THREE.PlaneGeometry(2, 2), new THREE.ShaderMaterial({
        transparent: true, depthWrite: false, depthTest: false, toneMapped: false, uniforms: towerUniforms,
        vertexShader: `
            varying vec2 vUv;
            void main() {
                vUv = uv;
                gl_Position = vec4(position.xy, 0.0, 1.0);
            }
        `,
        fragmentShader: `
            uniform sampler2D uMap;
            uniform vec4 uRect;
            uniform float uTime;
            varying vec2 vUv;
            void main() {
                vec2 p = (vUv - uRect.xy) / uRect.zw;
                vec2 d = vec2(0.0063, 0.0039);
                vec4 tower = vec4(0.0);
                if (p.x > 0.0 && p.x < 1.0 && p.y > 0.0 && p.y < 1.0) {
                    tower = texture2D(uMap, p) * 0.28;
                    tower += (texture2D(uMap, p + vec2(d.x, 0.0)) + texture2D(uMap, p - vec2(d.x, 0.0))
                        + texture2D(uMap, p + vec2(0.0, d.y)) + texture2D(uMap, p - vec2(0.0, d.y))) * 0.18;
                }
                vec3 blue = vec3(0.079, 0.046, 0.108);
                vec3 color = mix(blue, tower.rgb / max(0.001, tower.a), 0.66);
                float mountainMist = exp(-pow((p.y - 0.22 - sin(uTime * 0.23 + p.x * 1.24) * 0.034) / 0.24, 2.0)
                    - pow((p.x - 0.52) / 2.25, 2.0)) * 0.24;
                float silhouette = tower.a * (0.92 - mountainMist * 1.45) * smoothstep(-0.01, 0.18, p.y);
                float alpha = silhouette + mountainMist * (1.0 - silhouette);
                gl_FragColor = vec4(mix(blue, color, silhouette / max(alpha, 0.001)), alpha);
                #include <colorspace_fragment>
            }
        `
    }));
    distantTower.frustumCulled = false;
    distantTower.renderOrder = -3;
    g0.add(distantTower);
    const previousClear = new THREE.Color();
    let towerRendered = false;
    const lakeProjection = new THREE.Matrix4();
    const clipPoint = new THREE.Vector4();
    let boatTravel = 0;

    const veilTex = makeTexture(1024, 640, (c2, w, h) => {
        c2.clearRect(0, 0, w, h);
        for (let i = 0; i < 3200; i++) {
            c2.fillStyle = i % 2 ? 'rgba(255,255,255,0.03)' : 'rgba(8,10,36,0.05)';
            c2.fillRect(Math.random() * w, Math.random() * h, 1 + Math.random() * 2, 1);
        }
        vignetteAlpha(c2, w, h, 0.72, 0.42);
    });
    g0.add(screenLayer(veilTex, { opacity: 0.92, order: 68 }));

    const moonTex = makeTexture(512, 512, (c2, w, h) => {
        c2.clearRect(0, 0, w, h);
        const body = c2.createRadialGradient(w * 0.44, h * 0.42, w * 0.04, w * 0.5, h * 0.5, w * 0.48);
        body.addColorStop(0, 'rgba(255,255,255,1)');
        body.addColorStop(0.5, 'rgba(246,245,255,1)');
        body.addColorStop(0.86, 'rgba(216,218,255,0.96)');
        body.addColorStop(1, 'rgba(200,206,255,0)');
        c2.fillStyle = body;
        c2.beginPath();
        c2.arc(w * 0.5, h * 0.5, w * 0.48, 0, TAU);
        c2.fill();
        c2.globalCompositeOperation = 'source-atop';
        [[0.36, 0.4, 0.11], [0.58, 0.33, 0.07], [0.63, 0.58, 0.1], [0.4, 0.65, 0.06], [0.5, 0.5, 0.05]].forEach(([mx, my, mr]) => {
            const sea = c2.createRadialGradient(w * mx, h * my, 0, w * mx, h * my, w * mr);
            sea.addColorStop(0, 'rgba(148,158,222,0.3)');
            sea.addColorStop(1, 'rgba(148,158,222,0)');
            c2.fillStyle = sea;
            c2.fillRect(0, 0, w, h);
        });
        c2.globalCompositeOperation = 'source-over';
    });

    const LAKE_LEVEL = -1.66;
    const MOON_X = -1.18;
    const MOON_Z = -0.55;
    const MOON_TOP = 2.22;
    const MOON_CONTACT = LAKE_LEVEL + 0.46;
    const MOON_TOUCH_TIME = 4.3;
    const MOON_SINK_TIME = 5.19;
    const MOON_CYCLE = 10;
    const moon = group(core, MOON_X, MOON_TOP, MOON_Z);
    const contactWorld = { value: new THREE.Vector3() };
    const waveAge = { value: -1 };
    const moonUniforms = {
        uMap: { value: moonTex },
        uContact: contactWorld,
        uWaveAge: waveAge,
        uVisibility: { value: 1 }
    };
    const moonDisc = new THREE.Mesh(new THREE.PlaneGeometry(2.05, 1.25), new THREE.ShaderMaterial({
        transparent: true, depthWrite: false, uniforms: moonUniforms,
        vertexShader: `
            varying vec2 vLocal;
            varying float vHeight;
            void main() {
                vLocal = position.xy;
                vec4 world = modelMatrix * vec4(position, 1.0);
                vHeight = world.y;
                gl_Position = projectionMatrix * viewMatrix * world;
            }
        `,
        fragmentShader: `
            uniform sampler2D uMap;
            uniform vec3 uContact;
            uniform float uWaveAge;
            uniform float uVisibility;
            varying vec2 vLocal;
            varying float vHeight;
            void main() {
                vec2 source = vLocal;
                float coverage = 1.0;
                float wet = 0.0;
                float crest = 0.0;
                if (uWaveAge >= 0.0) {
                    float t = uWaveAge;
                    float immersion = smoothstep(0.0, 0.33, t);
                    float height = vHeight - uContact.y;
                    float surface = immersion * (sin(vLocal.x * 14.0 - t * 13.0) * 0.055
                        + sin(vLocal.x * 31.0 + t * 18.0) * 0.023);
                    float above = height - surface;
                    coverage = smoothstep(-0.007, 0.012, above);
                    wet = (1.0 - smoothstep(0.015, 0.43, above)) * immersion;
                    float band = source.y * 35.0 - t * 26.0;
                    float current = sin(band + sin(source.x * 8.0 + t * 6.0) * 1.3);
                    float chop = sin(band * 1.93 - sin(band * 0.47) * 1.4 + source.x * 11.0);
                    source.x = (source.x + wet * (current * 0.21 + chop * 0.095)) / (1.0 + wet * 0.56);
                    source.y = source.y / mix(1.0, 0.58, immersion)
                        + wet * (sin(source.x * 23.0 - t * 17.0) * 0.078 + chop * 0.048);
                    crest = wet * smoothstep(0.58, 1.0, current) * (0.43 + 0.57 * chop * chop);
                }
                vec2 uv = source + 0.5;
                if (coverage <= 0.0 || any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) discard;
                vec4 body = texture2D(uMap, uv);
                vec3 light = mix(body.rgb, body.rgb * vec3(0.61, 0.69, 0.91), wet);
                light += vec3(0.37, 0.23, 0.42) * crest;
                gl_FragColor = vec4(light, body.a * coverage * uVisibility);
                #include <colorspace_fragment>
            }
        `
    }));
    moonDisc.renderOrder = 4;
    moon.add(moonDisc);
    const moonHalo = glow(moon, 0xf6acd6, 2.7, 0.45, 0, 0, -0.06);
    moonHalo.renderOrder = 3;
    const moonCore = glow(moon, 0xffffff, 1.35, 0.5, 0, 0, -0.03);
    moonCore.renderOrder = 3;

    const waterUniforms = {
        uTime: { value: 0 },
        uMoon: { value: new THREE.Vector3() },
        uMoonLight: { value: 1 },
        uContact: contactWorld,
        uBoat: { value: new THREE.Vector3() },
        uTowerFoot: { value: new THREE.Vector2() },
        uWaveAge: waveAge,
        uFracture: { value: makeLiuliFracture(makeTexture, lowPower) },
        uFractureMask: { value: null },
        uShoreFrame: shore.material.uniforms.uFrame,
        uPortraitWake: { value: new THREE.Vector4(0, 0, -1, 0) }
    };
    const waterMaterial = new THREE.ShaderMaterial({
        transparent: true,
        depthWrite: false,
        uniforms: waterUniforms,
        vertexShader: `
            varying vec3 vWorld;
            varying vec2 vLake;
            varying vec4 vClip;
            void main() {
                vec4 world = modelMatrix * vec4(position, 1.0);
                vWorld = world.xyz;
                vLake = position.xy;
                gl_Position = projectionMatrix * viewMatrix * world;
                vClip = gl_Position;
            }
        `,
        fragmentShader: `
            uniform float uTime;
            uniform vec3 uMoon;
            uniform float uMoonLight;
            uniform vec3 uContact;
            uniform vec3 uBoat;
            uniform vec2 uTowerFoot;
            uniform float uWaveAge;
            uniform sampler2D uFracture;
            uniform sampler2D uFractureMask;
            uniform vec4 uShoreFrame;
            uniform vec4 uPortraitWake;
            varying vec3 vWorld;
            varying vec2 vLake;
            varying vec4 vClip;

            void main() {
                vec2 p = vWorld.xz;
                vec2 delta = p - uContact.xz;
                float excursion = sin(p.y * 13.0 + p.x * 0.6 + uTime * 0.78) * 0.011;
                float crossRipple = sin(p.x * 5.4 + p.y * 9.8 - uTime * 0.57) * 0.008;
                vec2 slope = vec2(crossRipple, excursion);
                vec3 fractureLight = vec3(0.0);
                float reflectionShift = 0.0;
                float shore = 1.0 - smoothstep(-9.0, 12.0, vLake.y);
                vec2 screenUv = vClip.xy / vClip.w * 0.5 + 0.5;
                if (uWaveAge >= 0.0 && uWaveAge < 5.6) {
                    // The photograph's waterline uses the same crop as the shore layer.
                    float shoreY = screenUv.y * uShoreFrame.y + uShoreFrame.w;
                    float coverage = (1.0 - smoothstep(0.458, 0.468, shoreY))
                        * (1.0 - texture2D(uFractureMask, screenUv).r);
                    vec2 surface = delta * vec2(0.86, 1.18);
                    float radius = length(surface);
                    vec2 outward = surface / max(0.001, radius);
                    // Keep a tight fracture at the contact point and reach the far bank within the descent cycle.
                    float distanceAcrossLake = 3.0 * log(1.0 + radius * 0.72);
                    vec2 fractureUv = outward * distanceAcrossLake / 27.0 + 0.5;
                    vec2 uvDx = dFdx(fractureUv);
                    vec2 uvDy = dFdy(fractureUv);
                    vec3 glass = textureGrad(uFracture, fractureUv, uvDx, uvDy).rgb;
                    vec2 facet = glass.rg * 2.0 - 1.0;
                    float travel = distanceAcrossLake * (1.0 + 0.15 * outward.x - 0.09 * outward.y)
                        + sin(surface.x * 2.1 + surface.y * 1.6) * min(radius * 0.23, 0.22)
                        + facet.x * min(radius * 0.32, 0.36);
                    float front = travel - uWaveAge * 2.95;
                    float swell = exp(-abs(front) * 1.65);
                    float trailing = exp(-abs(front + 0.92) * 2.55);
                    float fadeIn = smoothstep(0.0, 0.045, uWaveAge);
                    float decay = exp(-uWaveAge * 0.42) * fadeIn * (1.0 - smoothstep(4.5, 5.6, uWaveAge)) * coverage;
                    float burst = exp(-radius * 1.45 - uWaveAge * 3.8) * fadeIn * coverage;
                    float brokenWater = (swell + trailing * 0.48) * decay + burst;
                    float crest = sin(front * 9.5 + facet.y * 2.8);
                    slope += (outward * crest * 0.073 + facet * 0.26) * brokenWater;
                    reflectionShift = dot(facet, vec2(2.1, 3.3)) * brokenWater;

                    float angle = dot(facet, vec2(-0.72, 0.59));
                    float glint = smoothstep(-0.21, 0.62, angle + crest * 0.22);
                    vec3 tint = mix(vec3(0.70, 0.32, 0.59), vec3(0.40, 0.64, 0.86), smoothstep(-0.30, 0.63, facet.y));
                    float bevel = glass.b * (0.34 + 0.66 * glint);
                    fractureLight = tint * (bevel * 3.5 + glint * 0.20) * brokenWater;
                    // Only a few short sections of each bevel catch the sharpest light.
                    float spark = smoothstep(0.23, 0.74, glass.b) * glint * smoothstep(0.76, 1.0, crest);
                    fractureLight += vec3(0.96, 0.80, 0.92) * (spark * swell * decay * 1.65 + glass.b * burst * 3.2);
                    // The last light from the sinking disc travels along the broken surface.
                    float sinking = smoothstep(0.07, 0.26, uWaveAge) * (1.0 - smoothstep(0.44, 1.18, uWaveAge));
                    float folded = sin(surface.y * 21.0 - uWaveAge * 13.0 + facet.x * 1.8
                        + sin(surface.x * 5.2 - uWaveAge * 4.0) * 1.3);
                    float streaks = smoothstep(0.58, 0.97, folded) * (0.22 + glint * 0.78);
                    float spill = exp(-abs(front + 0.46) * 2.05 - abs(surface.x) * 0.75 - abs(surface.y) * 0.9);
                    fractureLight += vec3(0.62, 0.61, 0.94) * streaks * spill * sinking * coverage;
                }
                vec3 n = normalize(vec3(slope.x, 1.0, slope.y));
                vec3 incident = normalize(vWorld - cameraPosition);
                vec3 reflectedRay = reflect(incident, n);
                vec3 toMoon = uMoon - vWorld;
                float unsettled = smoothstep(0.0, 0.20, uWaveAge) * (1.0 - smoothstep(0.52, 0.88, uWaveAge));
                if (unsettled > 0.0) {
                    toMoon.x += unsettled * (sin(delta.y * 23.0 - uWaveAge * 20.0) * 0.23
                        + sin(delta.y * 41.0 + delta.x * 5.0 + uWaveAge * 14.0) * 0.09);
                }
                float reflectedDistance = max(0.0, dot(reflectedRay, toMoon));
                float mirror = length(toMoon - reflectedRay * reflectedDistance);
                float reflectedLight = uMoonLight * smoothstep(-0.12, 0.28, uMoon.y - vWorld.y);
                float moon = (1.0 - smoothstep(0.32, 0.61, mirror)) * reflectedLight;
                float halo = exp(-mirror * 2.2) * reflectedLight;

                float fresnel = pow(1.0 - max(0.0, dot(n, -incident)), 3.2);
                float silk = 0.5 + 0.5 * sin(p.y * 28.0 + sin(p.x * 4.0 + p.y * 1.3) * 1.4 + uTime * 0.8 + reflectionShift);
                vec3 water = mix(vec3(0.031, 0.011, 0.042), vec3(0.166, 0.054, 0.139), fresnel);
                water += vec3(0.35, 0.15, 0.30) * silk * fresnel * 0.13;
                water += (vec3(0.93, 0.61, 0.85) * moon + vec3(0.52, 0.23, 0.45) * halo) * (0.55 + silk * 0.4);
                water += fractureLight * mix(0.18, 1.0, shore);
                float portraitRadius = length((p - uPortraitWake.xy) * vec2(1.0, 1.24));
                float floatAge = uPortraitWake.z;
                float shoulderWave = exp(-abs(portraitRadius - floatAge * 0.82) * 5.2)
                    * exp(-max(0.0, floatAge) * 0.86) * smoothstep(0.0, 0.35, floatAge);
                float settleAge = floatAge - 2.0;
                float settleWave = exp(-abs(portraitRadius - settleAge * 0.63) * 6.0)
                    * exp(-max(0.0, settleAge) * 0.94) * smoothstep(0.0, 0.35, settleAge);
                water += vec3(0.31, 0.15, 0.29) * (shoulderWave + settleWave * 0.67) * uPortraitWake.w * (0.58 + silk * 0.42);

                vec2 wakeDelta = p - uBoat.xz;
                float wakeLine = exp(-abs(abs(wakeDelta.y) - max(0.0, -wakeDelta.x) * 0.23) * 8.5);
                float wakeLength = smoothstep(-3.4, -0.4, wakeDelta.x) * (1.0 - smoothstep(-0.6, 0.1, wakeDelta.x));
                water += vec3(0.27, 0.14, 0.23) * wakeLine * wakeLength * (0.17 + 0.16 * silk);
                vec3 lanternRay = uBoat - vWorld;
                float lamp = length(lanternRay - reflectedRay * max(0.0, dot(reflectedRay, lanternRay)));
                water += vec3(0.55, 0.23, 0.069) * exp(-lamp * 11.0) * (0.42 + silk * 0.58);
                float twinkle = sin(p.x * 13.0 + p.y * 9.0 + uTime * 0.56) * sin(p.x * 6.0 - p.y * 21.0);
                water += vec3(0.14, 0.26, 0.33) * smoothstep(0.91, 1.0, twinkle) * fresnel * 0.21;
                vec2 belowTower = screenUv - uTowerFoot;
                float reflectionWidth = exp(-abs(belowTower.x + crossRipple * 0.45) * 119.0);
                float reflectionLength = (1.0 - smoothstep(0.018, 0.13, -belowTower.y)) *
                    (1.0 - smoothstep(-0.01, 0.0, belowTower.y));
                water += vec3(0.43, 0.24, 0.12) * reflectionWidth * reflectionLength * (0.22 + silk * 0.78);
                gl_FragColor = vec4(water, shore * 0.96);
                #include <colorspace_fragment>
            }
        `
    });
    const lake = new THREE.Mesh(new THREE.PlaneGeometry(96, 78), waterMaterial);
    lake.rotation.x = -Math.PI / 2;
    lake.position.set(0, LAKE_LEVEL, -20);
    core.add(lake);

    const petalShape = new THREE.Shape();
    petalShape.moveTo(0, -0.91);
    petalShape.bezierCurveTo(-0.19, -0.52, -0.81, -0.11, -0.70, 0.46);
    petalShape.bezierCurveTo(-0.78, 0.76, -0.22, 0.87, 0.05, 0.59);
    petalShape.bezierCurveTo(0.39, 0.92, 0.75, 0.67, 0.64, 0.39);
    petalShape.bezierCurveTo(0.66, -0.11, 0.20, -0.60, 0, -0.91);
    const petalGeometry = new THREE.ShapeGeometry(petalShape, 7);
    const petalMaterial = new THREE.MeshBasicMaterial({ side: THREE.DoubleSide, transparent: true, opacity: 0.72, depthWrite: false });
    const petalCount = lowPower ? 35 : 58;
    const driftingPetals = new THREE.InstancedMesh(petalGeometry, petalMaterial, petalCount);
    driftingPetals.frustumCulled = false;
    driftingPetals.renderOrder = 16;
    core.add(driftingPetals);
    const petalPose = new THREE.Object3D();
    const petalPalette = ['#ed92ae', '#ac3f63', '#e56c88', '#f6adc2', '#b476a0'].map(color => new THREE.Color(color));
    const petalSeeds = Array.from({ length: petalCount }, (_, i) => {
        driftingPetals.setColorAt(i, petalPalette[i % petalPalette.length]);
        return { x: (Math.random() - 0.5) * 15, z: -7.8 + Math.random() * 11.5,
            phase: Math.random() * TAU, size: 0.035 + Math.random() * 0.095 };
    });
    const blossomCenters = [[-4.5, 0.25, 0.16], [-2.15, 0.92, 0.12], [0.2, -2.4, 0.12], [2.25, 1.22, 0.16],
        [4.3, 0.82, 0.21], [5.35, -3.1, 0.15], [1.7, -4.3, 0.105]];
    const blossomPetals = new THREE.InstancedMesh(petalGeometry, petalMaterial, blossomCenters.length * 5);
    blossomPetals.renderOrder = 16;
    blossomPetals.frustumCulled = false;
    for (let i = 0; i < blossomPetals.count; i++) blossomPetals.setColorAt(i, petalPalette[i % petalPalette.length]);
    core.add(blossomPetals);

    const goldFeathers = makeFalling({
        count: lowPower ? 28 : 54, yMin: -0.9, ySpan: 3.2, spreadX: 5.6, centerX: -0.7,
        zMin: -5, zSpan: 5.4, colors: ['#ffe1a5', '#edafb4', '#d49e71'], size: 4.2, opacity: 0,
        speedMin: 0.14, speedMax: 0.43, swayX: 0.9, swayZ: 0.45, fall: 1, flicker: 0.58
    });
    goldFeathers.points.renderOrder = 17;
    core.add(goldFeathers.points);
    const boat = group(core, -3.8, LAKE_LEVEL + 0.055, -3.5);
    boat.scale.setScalar(1.23);
    const hull = new THREE.Shape();
    hull.moveTo(-0.71, 0);
    hull.quadraticCurveTo(-0.43, -0.21, 0.17, -0.20);
    hull.quadraticCurveTo(0.55, -0.17, 0.81, 0);
    hull.quadraticCurveTo(0.48, 0.13, -0.27, 0.13);
    hull.quadraticCurveTo(-0.52, 0.12, -0.71, 0);
    const hullGeometry = new THREE.ExtrudeGeometry(hull, { depth: 0.10, bevelEnabled: true, bevelThickness: 0.035, bevelSize: 0.025, bevelSegments: 2 });
    hullGeometry.rotateX(-Math.PI / 2);
    hullGeometry.translate(0, -0.085, 0);
    const hullMesh = new THREE.Mesh(hullGeometry, new THREE.MeshPhongMaterial({
        color: '#584845', emissive: '#473a3a', specular: '#a18a75', shininess: 13
    }));
    boat.add(hullMesh);
    const cabin = new THREE.Mesh(new THREE.CylinderGeometry(0.19, 0.19, 0.6, 12, 1, false, 0, Math.PI), flat('#57505b', { side: THREE.DoubleSide }));
    cabin.rotation.set(0, 0, Math.PI / 2);
    cabin.position.set(-0.075, 0.095, 0.01);
    boat.add(cabin);
    const gunwale = new THREE.Line(
        new THREE.BufferGeometry().setFromPoints(hull.getPoints(32).map(p => new THREE.Vector3(p.x, 0.06, -p.y))),
        new THREE.LineBasicMaterial({ color: '#a4918d', transparent: true, opacity: 0.7 })
    );
    boat.add(gunwale);
    const lamp = group(boat, 0.49, 0.17, 0);
    const lantern = new THREE.Mesh(new THREE.SphereGeometry(0.048, 10, 6), flat('#ffe1a1'));
    lantern.scale.y = 1.27;
    lamp.add(lantern);
    glow(lamp, 0xffbc6f, 0.45, 0.58, 0, 0, 0).renderOrder = 13;

    const bird = group(core, -2.8, 1.52, -1.9);
    const feather = new THREE.Shape();
    feather.moveTo(0, 0);
    feather.bezierCurveTo(0.13, 0.10, 0.33, 0.19, 0.53, 0.045);
    feather.lineTo(0.48, -0.005);
    feather.lineTo(0.40, 0.01);
    feather.lineTo(0.42, -0.04);
    feather.lineTo(0.33, -0.027);
    feather.lineTo(0.31, -0.087);
    feather.quadraticCurveTo(0.12, -0.17, 0, 0);
    const wingGeometry = new THREE.ShapeGeometry(feather, 14);
    const wingMaterial = flat('#709bab', { side: THREE.DoubleSide });
    const wings = [-1, 1].map(side => {
        const hinge = group(bird, side * 0.036, 0, 0);
        const wing = new THREE.Mesh(wingGeometry, wingMaterial);
        wing.scale.x = side;
        hinge.add(wing);
        return { hinge, side };
    });
    const birdBody = new THREE.Mesh(new THREE.SphereGeometry(1, 12, 8), flat('#293e57'));
    birdBody.scale.set(0.069, 0.083, 0.19);
    bird.add(birdBody);
    const birdTail = new THREE.Mesh(wingGeometry, flat('#45657a', { side: THREE.DoubleSide }));
    birdTail.rotation.z = -Math.PI / 2;
    birdTail.scale.set(0.47, 0.38, 1);
    birdTail.position.y = -0.04;
    bird.add(birdTail);
    bird.visible = false;
    const rainCount = lowPower ? 45 : 90;
    const rainSeeds = Array.from({ length: rainCount }, () => [Math.random() * 13 - 6.5, Math.random() * 5.5, Math.random() * 6.2 - 4.8]);
    const rainGeometry = new THREE.BufferGeometry();
    const rainPositions = new THREE.BufferAttribute(new Float32Array(rainCount * 6), 3).setUsage(THREE.DynamicDrawUsage);
    rainGeometry.setAttribute('position', rainPositions);
    const rain = new THREE.LineSegments(rainGeometry, new THREE.LineBasicMaterial({
        color: '#a5c2d0', transparent: true, opacity: 0, depthWrite: false
    }));
    rain.renderOrder = 9;
    rain.frustumCulled = false;
    core.add(rain);

    const contact = group(core, MOON_X, LAKE_LEVEL, MOON_Z);
    const bloom = glow(contact, 0xeea9df, 2.2, 0, 0, 0.08, 0.12);
    bloom.renderOrder = 12;

    const stars = makeFalling({
        count: lowPower ? 90 : 180, yMin: -3.2, ySpan: 7, spreadX: 5.6, centerX: -0.2,
        zMin: -2.6, zSpan: 4.6, colors: ['#ffffff', '#dfe6ff'], size: 2.2, opacity: 0.5,
        speedMin: 0.03, speedMax: 0.09, swayX: 0.25, swayZ: 0.18, fall: 1, flicker: 1
    });
    core.add(stars.points);

    const dust = makeFalling({
        count: lowPower ? 60 : 140, yMin: -2.4, ySpan: 4.8, spreadX: 2.4, centerX: -0.7,
        zMin: -0.6, zSpan: 2.2, colors: ['#ffffff', '#e6dcff', '#ffd6ea'], size: 3.0, opacity: 0.4,
        speedMin: 0.05, speedMax: 0.14, swayX: 0.3, swayZ: 0.16, fall: -1, flicker: 0.4
    });
    core.add(dust.points);

    const girl = group(core, 1.07, -1.24, 0.1);
    girl.rotation.y = 0.08;
    const girlFig = kit.figure({
        layers: [{ color: 'liuli-portrait.webp', depth: 'liuli-portrait-depth.webp', amp: 0.24, aspect: 1, motionAnchor: [0.18, 0.59], waterline: true }],
        width: 4.35, sway: 0.034, swayFreq: 0.9, breath: 0.018,
        lightDir: [-0.35, 0.45, 0.82], lightColor: '#ffbfdc', lightIntensity: 0.5, ambient: 0.8,
        rim: '#f5b4df', rimAmt: 0.19, order: 20
    });
    girl.add(girlFig.group);

    const butterflyHome = new THREE.Vector3(-0.32, -0.64, 0.69);
    const butterfly = group(core, butterflyHome.x, butterflyHome.y, butterflyHome.z);
    butterfly.rotation.y = -0.16;
    const butterflyFig = kit.figure({
        layers: [{
            color: 'liuli-butterfly.webp', depth: 'liuli-butterfly-depth.webp', amp: 0.16, z: 0, aspect: 1,
            float: { amp: 0.05, freq: 0.8, rot: 0.06, phase: 0.7 }
        }],
        width: 0.78, sway: 0, swayFreq: 0.8, breath: 0.006,
        lightDir: [-0.3, 0.5, 0.8], lightColor: '#ffffff', lightIntensity: 0.45, ambient: 0.86,
        rim: '#ffffff', rimAmt: 0.1, order: 24
    });
    butterfly.add(butterflyFig.group);

    const flowers = group(core, 0.64, -1.46, 0.32);
    flowers.rotation.y = -0.08;
    const flowersFig = kit.figure({
        layers: [{
            color: 'liuli-flowers.webp', depth: 'liuli-flowers-depth.webp', amp: 0.22, z: 0, aspect: 1,
            float: { amp: 0.03, freq: 0.55, rot: 0.03, phase: 2.1 }
        }],
        width: 1.48, sway: 0, swayFreq: 0.55, breath: 0.006, opacity: 0.72,
        lightDir: [-0.3, 0.5, 0.8], lightColor: '#ffffff', lightIntensity: 0.45, ambient: 0.84,
        rim: '#f2ecff', rimAmt: 0.1, order: 22
    });
    flowers.add(flowersFig.group);
    const fractureMask = makeLiuliFractureMask(THREE, lowPower, [girlFig, butterflyFig, flowersFig]);
    waterUniforms.uFractureMask.value = fractureMask.texture;

    const mistTex = makeTexture(256, 256, (c2, w, h) => {
        c2.clearRect(0, 0, w, h);
        const puff = c2.createRadialGradient(w * 0.5, h * 0.5, 0, w * 0.5, h * 0.5, w * 0.5);
        puff.addColorStop(0, 'rgba(255,255,255,1)');
        puff.addColorStop(0.45, 'rgba(255,255,255,0.72)');
        puff.addColorStop(0.78, 'rgba(255,255,255,0.2)');
        puff.addColorStop(1, 'rgba(255,255,255,0)');
        c2.fillStyle = puff;
        c2.fillRect(0, 0, w, h);
    });
    const mists = [
        [1.25, -1.75, 0.2, 3.9, 1.45, 0.9], [0.35, -1.95, 0.22, 2.8, 1.05, 0.6],
        [-4.2, -1.37, -5.1, 7.1, 0.56, 0.36], [3.1, -1.36, -8.5, 8.0, 0.7, 0.42],
        [-7.5, -0.97, -10.0, 10.6, 0.78, 0.34], [1.2, -1.15, -13.7, 9.6, 1.2, 0.35]
    ].map(([mx, my, mz, mw, mh, mo], i) => {
        const puff = new THREE.Mesh(new THREE.PlaneGeometry(mw, mh), flat(i < 2 ? '#a55e80' : '#784b73',
            { map: mistTex, transparent: true, opacity: mo, depthWrite: false }));
        puff.position.set(mx, my, mz);
        puff.renderOrder = i < 2 ? 21 + i : 7;
        core.add(puff);
        return { mesh: puff, x: mx, y: my, opacity: mo, phase: i * 2.3 };
    });

    const look = {
        bg: 0x201530, fog: 0x3e284b, fogDensity: 0.004,
        hemiSky: 0xc5e3e8, hemiGround: 0x334955, hemiIntensity: 0.9,
        moonColor: 0xf2f4ff, moonIntensity: 1.2,
        fillColor: 0x8f9cff, fillIntensity: 0.5,
        exposure: 1.0
    };

    let enterE = 1;
    let flutter = 0;
    let moonTime = -1;
    let birdTime = -1;
    let floatAge = null;
    let floatLift = 0;
    let floatDip = 0;
    let floatRate = 1;
    const portraitWorld = new THREE.Vector3();

    function activate() {
        moonTime = -1;
        birdTime = -1;
        floatAge = null;
        flutter = 0;
    }
    let lastAspect = 0;

    function layout() {
        const aspect = window.innerWidth / Math.max(1, window.innerHeight);
        if (aspect === lastAspect) return;
        lastAspect = aspect;
        const narrow = aspect < 0.8;
        stage.position.set(narrow ? 0 : 0.6, narrow ? 0.4 : 0.7, 0);
        stage.scale.setScalar(narrow ? 0.96 : 1);
        const width = Math.min(0.90, aspect * 0.64);
        const center = narrow ? 0.63 : 0.47;
        const left = THREE.MathUtils.clamp(center - width * 0.5, 0, 1 - width);
        shore.material.uniforms.uFrame.value.set(width, 0.72, left, 0.03);
    }

    function enter(p) {
        enterE = p;
        layout();
    }

    function place(camera, renderer) {
        if (!towerRendered) {
            const previousTarget = renderer.getRenderTarget();
            const previousAlpha = renderer.getClearAlpha();
            renderer.getClearColor(previousClear);
            renderer.setRenderTarget(towerTarget);
            renderer.setClearColor(0, 0);
            renderer.render(towerScene, towerCamera);
            renderer.setRenderTarget(previousTarget);
            renderer.setClearColor(previousClear, previousAlpha);
            towerRendered = true;
        }
        // Align the rendered model with the mountain's slope in both crops.
        const crop = shore.material.uniforms.uFrame.value;
        const narrow = camera.aspect < 0.8;
        const x = ((narrow ? 0.663 : 0.564) - crop.z) / crop.x;
        const y = ((narrow ? 0.497 : 0.477) - crop.w) / crop.y;
        waterUniforms.uTowerFoot.value.set(x, (0.468 - crop.w) / crop.y);
        const height = narrow ? 0.29 : 0.36;
        const width = height * 3.64 / (towerHeight + 0.38) / camera.aspect;
        towerUniforms.uRect.value.set(x - width * 0.5, y, width, height);

        camera.updateMatrixWorld();
        core.updateWorldMatrix(true, false);
        lakeProjection.multiplyMatrices(camera.projectionMatrix, camera.matrixWorldInverse).multiply(core.matrixWorld);
        function horizontalOffset(position, fraction) {
            const ndc = fraction * 2 - 1;
            clipPoint.set(position.x, position.y, position.z, 1).applyMatrix4(lakeProjection);
            const axis = lakeProjection.elements;
            return (ndc * clipPoint.w - clipPoint.x) / (axis[0] - ndc * axis[3]);
        }

        contact.position.x += horizontalOffset(contact.position, narrow ? 0.35 : 0.40);
        moon.position.x = contact.position.x;
        boat.position.x += horizontalOffset(boat.position, (narrow ? 0.23 : 0.265) + boatTravel);

        const portraitOffset = horizontalOffset(girl.position, narrow ? 0.72 : 0.79);
        girl.position.x += portraitOffset;
        butterfly.position.x += portraitOffset;
        flowers.position.x = 0.64 + portraitOffset;
        mists[0].mesh.position.x += portraitOffset;
        mists[1].mesh.position.x += portraitOffset;
        moon.getWorldPosition(waterUniforms.uMoon.value);
        contact.getWorldPosition(waterUniforms.uContact.value);
        lamp.getWorldPosition(waterUniforms.uBoat.value);
        girl.getWorldPosition(portraitWorld);
        waterUniforms.uPortraitWake.value.x = portraitWorld.x;
        waterUniforms.uPortraitWake.value.y = portraitWorld.z;
        girlFig.setWaterLevel(0, waterUniforms.uContact.value.y);
        const waveAge = waterUniforms.uWaveAge.value;
        if (waveAge >= 0 && waveAge < 5.6) fractureMask.render(camera, renderer);
    }

    function triggerButterfly() {
        flutter = 1;
        butterflyFig.impulse(1);
        girlFig.impulse(0.7);
        flowersFig.impulse(0.6);
    }

    function lowerMoon() {
        moonTime = 0.95;
        birdTime = -1;
        triggerButterfly();
        if (floatAge === null) startFloat(-0.65 - Math.random() * 0.72);
    }

    function crossLake() { birdTime = 0; }

    function startFloat(delay = 0) {
        floatAge = delay;
        floatLift = 0.45 + Math.random() * 0.25;
        floatDip = 0.17 + Math.random() * 0.17;
        floatRate = 0.86 + Math.random() * 0.27;
    }


    function update(dt, t) {
        layout();
        const ent = easeOut(enterE);
        if (moonTime >= 0) {
            moonTime += dt;
            if (moonTime >= MOON_CYCLE) moonTime = -1;
        }
        if (birdTime >= 0) {
            birdTime += dt;
            if (birdTime > 5.8) birdTime = -1;
        }
        if (floatAge !== null) {
            floatAge += dt * floatRate;
            if (floatAge >= 5.7) floatAge = null;
        }
        const approach = THREE.MathUtils.smoothstep(moonTime, 0.95, MOON_TOUCH_TIME);
        const submerge = THREE.MathUtils.smoothstep(moonTime, MOON_TOUCH_TIME, MOON_SINK_TIME);
        const returning = moonTime >= MOON_CYCLE - 0.8;
        const visibility = returning ? THREE.MathUtils.smoothstep(moonTime, MOON_CYCLE - 0.8, MOON_CYCLE) : 1;
        const impactAge = Math.max(0, moonTime - MOON_TOUCH_TIME);
        const impact = moonTime >= MOON_TOUCH_TIME ? Math.exp(-impactAge * 1.8) : 0;
        const crossing = birdTime >= 0 ? birdTime : (moonTime >= 2.3 ? moonTime - 2.3 : -1);
        const flight = THREE.MathUtils.clamp(crossing / 5.8, 0, 1);
        const gust = Math.sin(flight * Math.PI);
        goldFeathers.uniforms.uTime.value = t;
        goldFeathers.uniforms.uOpacity.value = (0.17 + gust * 0.49 + impact * 0.27) * ent;
        petalSeeds.forEach(({ x, z, phase, size }, i) => {
            const wave = Math.sin(t * 0.74 + phase + impact * 0.52);
            const scatter = impact * (0.11 + size * 2.1);
            petalPose.position.set(x + Math.sin(t * 0.27 + phase) * 0.24 + gust * 0.28 + scatter * Math.cos(phase),
                LAKE_LEVEL + 0.041 + wave * 0.021 + scatter * 0.145, z + Math.cos(t * 0.31 + phase) * 0.15);
            petalPose.rotation.set(-Math.PI / 2 + wave * 0.12, 0.15 * wave, phase + t * 0.19);
            petalPose.scale.set(size, size * 0.88, 1);
            petalPose.updateMatrix();
            driftingPetals.setMatrixAt(i, petalPose.matrix);
        });
        driftingPetals.instanceMatrix.needsUpdate = true;
        blossomCenters.forEach(([x, z, radius], i) => {
            const spin = t * 0.14 + i * 1.57;
            const cx = x + Math.sin(t * 0.38 + i) * 0.18 + gust * 0.21;
            const cz = z + Math.cos(t * 0.22 + i) * 0.15;
            const y = LAKE_LEVEL + 0.044 + Math.sin(t * 1.1 + i) * 0.021;
            for (let k = 0; k < 5; k++) {
                const angle = spin + k * TAU / 5;
                petalPose.position.set(cx + Math.sin(angle) * radius * 0.63, y, cz + Math.cos(angle) * radius * 0.63);
                petalPose.rotation.set(-Math.PI / 2 + Math.sin(t * 0.76 + k) * 0.10, 0, angle);
                petalPose.scale.set(radius * 0.62, radius, 1);
                petalPose.updateMatrix();
                blossomPetals.setMatrixAt(i * 5 + k, petalPose.matrix);
            }
        });
        blossomPetals.instanceMatrix.needsUpdate = true;

        backdrop.uniforms.uTime.value = t;
        shore.material.uniforms.uTime.value = t;
        towerUniforms.uTime.value = t;
        stars.uniforms.uTime.value = t;
        dust.uniforms.uTime.value = t;
        flutter *= Math.exp(-dt * 1.3);

        core.scale.setScalar(0.92 + 0.08 * ent);
        const lean = flutter * 0.84 + approach * (1 - submerge) * 0.32;
        const swellTime = floatAge ?? -1;
        const rise = THREE.MathUtils.smoothstep(swellTime, 0, 1.75) *
            (1 - THREE.MathUtils.smoothstep(swellTime, 1.9, 3.65));
        const dip = THREE.MathUtils.smoothstep(swellTime, 2.55, 4.03) *
            (1 - THREE.MathUtils.smoothstep(swellTime, 4.1, 5.7));
        const buoyancy = Math.sin(t * 1.18 + impact * 0.8) * (0.068 + impact * 0.05) + rise * floatLift - dip * floatDip;
        const drift = Math.sin(t * 0.32) * 0.29;
        boatTravel = drift * 0.055 + gust * 0.04;
        boat.position.y = LAKE_LEVEL + 0.055 + Math.sin(t * 1.4) * 0.025;
        boat.position.z = -1.88 + drift * 0.3;
        boat.rotation.set(0.04 * Math.sin(t * 1.3), -0.33 + drift * 0.25, 0.037 * Math.cos(t * 1.04));
        bird.visible = crossing >= 0 && crossing < 5.8;
        if (bird.visible) {
            bird.position.set(-6.5 + flight * 13, 0.62 + Math.sin(flight * Math.PI) * 1.35 + Math.cos(flight * TAU * 1.6) * 0.19, -4.4 + gust * 2.2);
            bird.scale.setScalar(0.6 + gust * 0.28);
            bird.rotation.set(0.22 + gust * 0.29, 0.22, -0.28 + flight * 0.8);
            wings.forEach(({ hinge, side }) => {
                hinge.rotation.y = side * (0.2 + Math.sin(crossing * (17 - 7 * gust)) * 0.67);
            });
        }
        rain.visible = crossing > 0.2 && crossing < 5;
        if (rain.visible) {
            rain.material.opacity = gust * 0.22 * (1 - impact * 0.36);
            rainSeeds.forEach(([x, y, z], i) => {
                const drop = (y + 5.5 - (crossing * (1.45 + (i % 5) * 0.19)) % 5.5) % 5.5;
                const shift = x + drop * 0.26;
                rainPositions.setXYZ(i * 2, shift, LAKE_LEVEL + drop, z);
                rainPositions.setXYZ(i * 2 + 1, shift - 0.066, LAKE_LEVEL + drop - 0.098 - (i % 3) * 0.032, z);
            });
            rainPositions.needsUpdate = true;
        }
        girl.position.set(1.07 - lean * 0.14, -1.24 + buoyancy - lean * 0.045, 0.1);
        girl.rotation.set(lean * 0.035 + rise * 0.055 - dip * 0.08,
            0.08 - lean * 0.19 + rise * 0.055, Math.sin(t * 0.84) * 0.016 + lean * 0.072 - rise * 0.047 + dip * 0.034);
        girlFig.moveLayer(0, -lean * 0.18, flutter * 0.19 + Math.sin(t * 1.4) * 0.022, lean * 0.1);
        girlFig.setGlow(impact * 0.15);
        butterfly.position.set(
            butterflyHome.x - flutter * 0.28 + 0.035 * Math.sin(t * 1.3),
            butterflyHome.y + buoyancy + flutter * 0.45 + 0.045 * Math.sin(t * 2.1),
            butterflyHome.z + flutter * 0.18
        );
        butterfly.rotation.y = -0.16 + Math.sin(t * (4.5 + flutter * 8)) * (0.18 + flutter * 0.45);
        girlFig.update(dt, t);
        butterflyFig.update(dt, t);
        flowersFig.update(dt, t);

        moon.position.y = returning ? MOON_TOP : THREE.MathUtils.lerp(MOON_TOP, MOON_CONTACT, approach) - submerge * 0.96;
        moonDisc.visible = returning || moonTime < MOON_SINK_TIME;
        moonUniforms.uVisibility.value = visibility * (0.65 + 0.35 * ent);
        const glowVisibility = moonUniforms.uVisibility.value * (1 - THREE.MathUtils.smoothstep(impactAge, 0, 0.24));
        moonHalo.material.opacity = 0.29 * glowVisibility;
        moonCore.material.opacity = 0.34 * glowVisibility;
        waterUniforms.uTime.value = t;
        waterUniforms.uMoonLight.value = moonUniforms.uVisibility.value;
        waterUniforms.uWaveAge.value = moonTime >= MOON_TOUCH_TIME ? impactAge : -1;
        waterUniforms.uPortraitWake.value.z = swellTime;
        waterUniforms.uPortraitWake.value.w = (0.9 + floatLift * 0.55) * (1 - THREE.MathUtils.smoothstep(swellTime, 4.8, 5.7));
        bloom.material.opacity = impact * Math.exp(-impactAge * 4.8) * 0.38;
        bloom.scale.setScalar(0.62 + Math.min(impactAge, 0.6) * 0.43);

        mists.forEach((m) => {
            m.mesh.position.x = m.x + Math.sin(t * 0.18 + m.phase) * (m.mesh.position.z < 0 ? 0.55 : 0.12);
            m.mesh.material.opacity = m.opacity * (0.6 + 0.4 * ent);
        });

        dust.uniforms.uOpacity.value = (0.38 + flutter * 0.45) * (0.5 + 0.5 * ent);
        dust.uniforms.uSize.value = 3.0 * (1 + flutter * 0.6);
    }

    return {
        group: g0, look, update, activate, enter, place, actions: [lowerMoon, crossLake, startFloat],
        sky: { zenith: '#18142d', horizon: '#805677' },
        mist: { flash: 1.05, flashWidth: 0.26, tintMix: 0.3, spark: 1.8 },
        dive: { depth: 1.1, drop: 0.05, side: 0.1, roll: 0.015 },
        distWide: 1.0, distNarrow: 1.2, targetWide: 1.33, targetNarrow: 0.77
    };
}
