export function createWutixueWorld(c) {
    const { kit, THREE, lowPower, basePath, makeTexture, flat, group, glow, screenLayer } = c;
    const stage = new THREE.Group();
    const texture = new THREE.TextureLoader().load(basePath + 'wutixue-ridge.webp');
    texture.colorSpace = THREE.SRGBColorSpace;
    const painting = screenLayer(texture, { order: -5 });
    painting.material.transparent = false;
    const skyUniforms = painting.material.uniforms;
    skyUniforms.uTime = { value: 0 };
    skyUniforms.uVeil = { value: 0 };
    skyUniforms.uRekindle = { value: 0 };
    painting.material.fragmentShader = `
        uniform sampler2D uMap;
        uniform float uTime;
        uniform float uVeil;
        uniform float uRekindle;
        varying vec2 vUv;
        void main() {
            vec3 sky = texture2D(uMap, vUv).rgb;
            vec2 delta = (vUv - vec2(0.677, 0.573)) * vec2(1.5, 1.0);
            float radius = length(delta);
            float breathing = 0.5 + 0.5 * sin(uTime * 1.55);
            float cover = sin(delta.y * 90.0 + delta.x * 16.0 + uTime * 0.96
                + 0.9 * sin(delta.x * 29.0 - uTime * 0.62));
            float cloud = smoothstep(-0.17, 0.94, cover) * exp(-radius * 7.4);
            sky *= 1.0 - exp(-radius * 11.0) * uVeil * 0.58 - cloud * (0.09 + uVeil * 0.19);

            float theta = atan(delta.y, delta.x + 0.0001);
            float rayA = max(0.0, cos(theta - 2.95 + sin(uTime * 0.48) * 0.10));
            float rayB = max(0.0, cos(theta - 0.48 - sin(uTime * 0.41) * 0.14));
            float rayC = max(0.0, cos(theta - 1.36 + sin(uTime * 0.55) * 0.12));
            float rays = (pow(rayA, 17.0) * 0.75 + pow(rayB, 30.0) + pow(rayC, 24.0) * 0.49)
                * exp(-radius * 4.9) * smoothstep(0.02, 0.07, radius);
            float halo = exp(-radius * mix(11.5, 6.8, 0.5 * breathing + 0.5 * uRekindle));
            float pulse = (0.24 + breathing * 0.19 + uRekindle * 0.49) * (1.0 - uVeil * 0.9);
            sky += vec3(0.84, 0.36, 0.12) * (halo * pulse + rays * (0.12 + uRekindle * 0.38) * (1.0 - uVeil));
            gl_FragColor = vec4(sky, 1.0);
            #include <colorspace_fragment>
        }
    `;
    stage.add(painting);
    const squallUniforms = {
        uFront: { value: -1 }, uPower: { value: 0 }, uWind: { value: 0 }
    };
    const squall = new THREE.Mesh(new THREE.PlaneGeometry(2, 2), new THREE.ShaderMaterial({
        transparent: true, depthWrite: false, depthTest: false, toneMapped: false, uniforms: squallUniforms,
        vertexShader: `
            varying vec2 vUv;
            void main() {
                vUv = uv;
                gl_Position = vec4(position.xy, 0.0, 1.0);
            }
        `,
        fragmentShader: `
            varying vec2 vUv;
            uniform float uFront;
            uniform float uPower;
            uniform float uWind;

            float hash(vec2 p) { return fract(sin(dot(p, vec2(126.1, 311.7))) * 43758.5453); }
            float noise(vec2 p) {
                vec2 grid = floor(p);
                vec2 f = fract(p);
                vec2 s = f * f * (3.0 - 2.0 * f);
                return mix(mix(hash(grid), hash(grid + vec2(1.0, 0.0)), s.x),
                    mix(hash(grid + vec2(0.0, 1.0)), hash(grid + vec2(1.0)), s.x), s.y);
            }
            void main() {
                vec2 p = vUv + vec2(0.0, vUv.x * 0.19);
                vec2 flow = p - vec2(uWind * 0.15, -uWind * 0.035);
                float threads = 0.63 * noise(flow * vec2(5.2, 42.0)) + 0.37 * noise(flow * vec2(12.0, 94.0));
                float band = exp(-pow((p.y - 0.47) * 3.6, 2.0));
                float front = exp(-pow((p.x - uFront + threads * 0.16) * 3.7, 2.0));
                float wake = exp(-pow((p.x - uFront + 0.33) * 2.45, 2.0)) * 0.38;
                float grains = smoothstep(0.39, 0.86, threads);
                vec3 color = mix(vec3(0.28, 0.38, 0.53), vec3(0.61, 0.72, 0.83), grains);
                gl_FragColor = vec4(color, uPower * band * (front + wake) * (0.19 + grains * 0.49));
                #include <colorspace_fragment>
            }
        `
    }));
    squall.frustumCulled = false;
    squall.renderOrder = 23;
    stage.add(squall);

    const shelter = group(stage, 0, 0, 0);
    const stance = group(shelter, 0, 0, 0);
    const travelerHeight = 3.15;
    const travelerAspect = 654 / 896;
    const travelers = kit.figure({
        layers: [{
            color: 'wutixue-travelers.webp', depth: 'wutixue-travelers-depth.webp', amp: 0.14,
            aspect: travelerAspect, sceneLight: '#ffb887', canopyPivot: [0.520, 0.704]
        }],
        width: travelerHeight * travelerAspect, segments: lowPower ? 42 : 80, sway: 0.043, swayFreq: 0.61, breath: 0.014,
        tint: '#dbe1ed', ambient: 0.86, lightColor: '#ffd1ba', lightIntensity: 0.27,
        lightDir: [0.69, 0.36, 0.61], rim: '#eaa4ad', rimAmt: 0.10, order: 12
    });
    travelers.group.position.y = travelerHeight * 0.47;
    stance.add(travelers.group);

    const shadowMap = makeTexture(192, 96, (ctx, w, h) => {
        ctx.scale(w, h);
        ctx.translate(0.5, 0.5);
        ctx.scale(1, 0.66);
        const shadow = ctx.createRadialGradient(0, 0, 0, 0, 0, 0.48);
        shadow.addColorStop(0, 'rgba(19,19,32,0.80)');
        shadow.addColorStop(0.52, 'rgba(19,19,32,0.44)');
        shadow.addColorStop(1, 'rgba(19,19,32,0)');
        ctx.fillStyle = shadow;
        ctx.fillRect(-0.5, -0.7, 1, 1.4);
    });
    const contact = new THREE.Mesh(new THREE.PlaneGeometry(2.45, 0.46), flat('#ffffff', {
        map: shadowMap, transparent: true, depthWrite: false
    }));
    contact.position.set(0, -0.045, -0.085);
    contact.renderOrder = 10;
    shelter.add(contact);

    const lantern = group(stance, -0.76, 0.33, 0.19);
    const wire = new THREE.MeshBasicMaterial({ color: '#574149' });
    const paper = new THREE.MeshBasicMaterial({ color: '#ffc58e' });
    const shade = new THREE.Mesh(new THREE.CylinderGeometry(0.085, 0.111, 0.23, 6), paper);
    lantern.add(shade);
    for (const y of [-0.122, 0.12]) {
        const rim = new THREE.Mesh(new THREE.CylinderGeometry(0.109, 0.104, 0.032, 6), wire);
        rim.position.y = y;
        lantern.add(rim);
    }
    const handle = new THREE.Mesh(new THREE.TorusGeometry(0.067, 0.009, 5, 14), wire);
    handle.position.y = 0.143;
    lantern.add(handle);
    const lampHalo = glow(lantern, 0xffad76, 0.88, 0.34, 0, 0, 0.08);
    lampHalo.renderOrder = 13;
    const lampWorld = new THREE.Vector3();

    const snowGeo = new THREE.BufferGeometry();
    const count = lowPower ? 600 : 1200;
    const positions = new Float32Array(count * 3);
    const seeds = new Float32Array(count);
    for (let i = 0; i < count; i++) {
        positions[i * 3] = Math.random();
        positions[i * 3 + 1] = Math.random();
        positions[i * 3 + 2] = THREE.MathUtils.lerp(-7.5, 3.7, Math.random());
        seeds[i] = Math.random();
    }
    snowGeo.setAttribute('position', new THREE.BufferAttribute(positions, 3));
    snowGeo.setAttribute('aSeed', new THREE.BufferAttribute(seeds, 1));
    const snowUniforms = {
        uTime: { value: 0 }, uWind: { value: 0 }, uGust: { value: 0 },
        uLamp: { value: lampWorld }, uLampPower: { value: 0 }
    };
    const snow = new THREE.Points(snowGeo, new THREE.ShaderMaterial({
        transparent: true,
        depthWrite: false,
        uniforms: snowUniforms,
        vertexShader: `
            uniform float uTime;
            uniform float uWind;
            uniform float uGust;
            uniform vec3 uLamp;
            uniform float uLampPower;
            attribute float aSeed;
            varying float vAlpha;
            varying float vStretch;
            varying float vWarmth;
            void main() {
                float drift = uWind * mix(0.57, 1.22, aSeed);
                float x = fract(position.x + drift * 0.038 + sin(uTime * 0.95 + aSeed * 8.0) * 0.012);
                float y = fract(position.y - uTime * mix(0.017, 0.063, aSeed) - drift * 0.009);
                vec3 p = vec3((x - 0.5) * 19.0, y * 10.0 - 2.8, position.z);
                vec4 view = modelViewMatrix * vec4(p, 1.0);
                gl_Position = projectionMatrix * view;
                float softness = 1.0 - smoothstep(0.0, 3.7, position.z) * 0.5;
                gl_PointSize = max(1.3, (3.3 + aSeed * 10.0) * (9.0 / max(-view.z, 2.0)) * (1.0 + uGust * 1.55));
                float edges = smoothstep(0.0, 0.07, x) * (1.0 - smoothstep(0.93, 1.0, x))
                    * smoothstep(0.0, 0.08, y) * (1.0 - smoothstep(0.92, 1.0, y));
                vAlpha = edges * softness * (0.36 + aSeed * 0.41 + uGust * 0.32);
                vStretch = 0.10 + uGust * 0.88 + aSeed * 0.1;
                vec3 fromLantern = (modelMatrix * vec4(p, 1.0)).xyz - uLamp;
                vWarmth = exp(-dot(fromLantern, fromLantern) * 0.58) * uLampPower;
            }
        `,
        fragmentShader: `
            varying float vAlpha;
            varying float vStretch;
            varying float vWarmth;
            void main() {
                vec2 p = gl_PointCoord - 0.5;
                p = mat2(0.85, -0.53, 0.53, 0.85) * p;
                p.x /= 0.86 + vStretch * 0.32;
                p.y /= max(0.12, 0.61 - vStretch * 0.42);
                float flake = 1.0 - smoothstep(0.12, 0.47, length(p));
                vec3 cold = vec3(0.71, 0.78, 0.91);
                vec3 warm = vec3(1.0, 0.71, 0.40);
                gl_FragColor = vec4(mix(cold, warm, vWarmth), flake * vAlpha);
                #include <colorspace_fragment>
            }
        `
    }));
    snow.frustumCulled = false;
    snow.renderOrder = 27;
    stage.add(snow);

    const source = new THREE.Vector3();
    const forward = new THREE.Vector3();
    const stageOrientation = new THREE.Quaternion();
    const stageScale = new THREE.Vector3();
    let wind = 0;
    let gustAge = -1;
    let lightAge = -1;
    let gust = 0;
    let ember = 0;

    function activate() {
        gustAge = -1;
        lightAge = -1;
        gust = 0;
        ember = 0;
    }
    function sweepSnow() { gustAge = 0; }
    function remember() { lightAge = 0; }

    function update(dt, time) {
        if (gustAge >= 0) gustAge += dt;
        if (lightAge >= 0) lightAge += dt;
        gust = THREE.MathUtils.smoothstep(gustAge, 0, 0.75) * (1 - THREE.MathUtils.smoothstep(gustAge, 2.25, 4.7));
        const clearing = THREE.MathUtils.smoothstep(gustAge, 2.45, 4.15) * (1 - THREE.MathUtils.smoothstep(gustAge, 6.4, 8.2));
        const memory = THREE.MathUtils.smoothstep(lightAge, 0.20, 1.75) * (1 - THREE.MathUtils.smoothstep(lightAge, 4.1, 6.8));
        ember = Math.max(clearing * 0.68, memory);
        wind += dt * (0.83 + gust * 5.2);
        squall.visible = gust > 0.001;
        squallUniforms.uPower.value = gust;
        squallUniforms.uFront.value = -0.25 + THREE.MathUtils.smoothstep(gustAge, 0.05, 3.2) * 1.70;
        squallUniforms.uWind.value = wind;
        snowUniforms.uTime.value = time;
        snowUniforms.uWind.value = wind;
        snowUniforms.uGust.value = gust;
        snowUniforms.uLampPower.value = ember * 0.95;
        skyUniforms.uTime.value = time;
        skyUniforms.uVeil.value = gust * (0.44 + 0.56 * Math.exp(-Math.pow((squallUniforms.uFront.value - 0.73) * 3.8, 2)));
        skyUniforms.uRekindle.value = Math.max(clearing, memory * 0.45);

        const tremor = Math.sin(time * 8.2) * gust;
        stance.rotation.z = 0.012 * Math.sin(time * 0.94) + gust * 0.105 - memory * 0.040;
        stance.rotation.y = gust * -0.15 + memory * 0.14;
        travelers.setWindPose(0, 0.06 + gust * 0.32, 0.031 * Math.sin(time * 1.7) + gust * 0.29 + tremor * 0.023 - ember * 0.09,
            0.025 * (1 + Math.sin(time * 1.15)) + gust * 0.29);
        lantern.position.set(-0.76 + gust * 0.17 - ember * 0.12, 0.33 + ember * 0.88 - gust * 0.05, 0.19);
        lantern.rotation.z = -gust * 0.62 + tremor * 0.09 + Math.sin(time * 2.13) * 0.11;
        const flicker = 0.91 + Math.sin(time * 5.5) * 0.06 + Math.sin(time * 12.1) * 0.03;
        lampHalo.material.opacity = 0.34 * flicker + ember * 0.50;
        lampHalo.scale.setScalar(0.86 + ember * 1.32);
        travelers.update(dt, time);
    }

    function place(camera) {
        camera.updateMatrixWorld();
        const aspect = camera.aspect;
        const narrow = aspect < 0.8;
        const width = narrow ? Math.min(0.57, aspect * 0.9) : Math.min(1, aspect / 1.5);
        const height = narrow ? 0.92 : Math.min(1, 1.5 / aspect);
        const center = narrow ? 0.505 : 0.52;
        const left = THREE.MathUtils.clamp(center - width * 0.5, 0, 1 - width);
        const bottom = narrow ? 0 : (1 - height) * 0.28;
        painting.material.uniforms.uFrame.value.set(width, height, left, bottom);

        const x = THREE.MathUtils.clamp((0.583 - left) / width, 0.48, 0.76);
        const y = (0.193 - bottom) / height;
        const depth = 10.5;
        source.set(2 * x - 1, 2 * y - 1, 0.5).unproject(camera).sub(camera.position).normalize();
        camera.getWorldDirection(forward);
        shelter.position.copy(camera.position).addScaledVector(source, depth / source.dot(forward));
        stage.worldToLocal(shelter.position);
        stage.getWorldQuaternion(stageOrientation);
        shelter.quaternion.copy(stageOrientation.invert()).multiply(camera.quaternion);
        const viewHeight = 2 * depth * Math.tan(THREE.MathUtils.degToRad(camera.fov * 0.5));
        stage.getWorldScale(stageScale);
        shelter.scale.setScalar(viewHeight * (narrow ? 0.32 : 0.43) / (travelerHeight * stageScale.y));
        shelter.updateMatrixWorld(true);
        lantern.getWorldPosition(lampWorld);
        travelers.setSceneLight(0, lampWorld, 0.26 + ember * 1.15);
    }

    return {
        group: stage, update, activate, place, actions: [sweepSnow, remember],
        look: {
            bg: 0x242e45, fog: 0x5a6680, fogDensity: 0.005, hemiSky: 0xe0d2e2, hemiGround: 0x454260,
            hemiIntensity: 0.65, moonColor: 0xe2e8ff, moonIntensity: 0.8, fillColor: 0xf1ac97,
            fillIntensity: 0.35, exposure: 1
        },
        sky: { zenith: '#2b405d', horizon: '#ca8794' },
        mist: { flash: 1.05, flashWidth: 0.24, tintMix: 0.42, spark: 1.4 },
        dive: { depth: 0.92, drop: 0.08, side: -0.04, roll: -0.018 },
        distWide: 1.0, distNarrow: 1.16, targetWide: 1.51, targetNarrow: 1.62
    };
}
