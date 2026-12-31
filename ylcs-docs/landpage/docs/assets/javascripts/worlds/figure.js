export function createFigureKit(c) {
    const { THREE, lowPower, basePath } = c;
    const loader = new THREE.TextureLoader();
    const cache = new Map();

    function texture(file, srgb) {
        const key = file + (srgb ? ':c' : ':d');
        if (!cache.has(key)) {
            const t = loader.load(basePath + file);
            t.colorSpace = srgb ? THREE.SRGBColorSpace : THREE.NoColorSpace;
            t.wrapS = t.wrapT = THREE.ClampToEdgeWrapping;
            t.anisotropy = 4;
            cache.set(key, t);
        }
        return cache.get(key);
    }

    const vertexShader = `
        uniform sampler2D uDepth;
        uniform float uAmp;
        uniform vec2 uSize;
        uniform float uTime;
        uniform float uSway;
        uniform float uSwayFreq;
        uniform float uSwayPhase;
        uniform float uPulse;
        uniform float uBreath;
        uniform vec2 uMotionAnchor;
        uniform vec3 uMotionOffset;
        #ifdef FIGURE_IDLE_POSE
            uniform vec4 uIdleHead;
            uniform vec4 uIdleChest;
            uniform vec4 uIdleHands;
            uniform vec4 uIdlePose;
            #ifdef FIGURE_IDLE_CLOTH
                uniform vec4 uClothHem;
                uniform vec4 uClothSleeveA;
                uniform vec4 uClothSleeveB;
                uniform float uClothWind;
            #endif

            float influence(vec2 uv, vec4 region) {
                return 1.0 - smoothstep(0.22, 1.0, length((uv - region.xy) / region.zw));
            }
        #endif
        #ifdef FIGURE_WIND
            uniform vec2 uCanopyPivot;
            uniform vec3 uWindPose;
        #endif
        varying vec2 vUv;
        varying vec3 vNormalV;
        varying vec3 vViewPos;
        #ifdef FIGURE_SCENE_LIGHT
            varying vec3 vScenePosition;
        #endif
        #ifdef FIGURE_WATERLINE
            uniform float uWaterLevel;
            varying vec3 vWaterPosition;
        #endif

        void main() {
            vUv = uv;
            float d = texture2D(uDepth, uv).r;
            vec2 e = vec2(1.0 / 384.0);
            float dx = texture2D(uDepth, uv + vec2(e.x, 0.0)).r - texture2D(uDepth, uv - vec2(e.x, 0.0)).r;
            float dy = texture2D(uDepth, uv + vec2(0.0, e.y)).r - texture2D(uDepth, uv - vec2(0.0, e.y)).r;
            vec3 p = position;
            p.z += d * uAmp;
            float swayW = mix(1.0 - uv.y, 1.0, 0.25);
            float wave = sin(uTime * uSwayFreq + uSwayPhase + uv.y * 3.4 + uv.x * 1.7);
            float lift = sin(uTime * uSwayFreq * 0.61 + uSwayPhase * 1.7 + uv.x * 2.6);
            p.x += (wave * uSway + uPulse * wave * 0.09) * swayW;
            p.y += (lift * uSway * 0.35 + uPulse * 0.03 * swayW) * swayW;
            p.z += uPulse * 0.06 * swayW + sin(uTime * 0.9 + uSwayPhase) * uBreath * d;
            p += uMotionOffset * (1.0 - smoothstep(0.035, 0.24, distance(uv, uMotionAnchor)));
            #ifdef FIGURE_IDLE_POSE
                vec2 neck = (uIdleHead.xy - vec2(0.5, 0.5 + uIdleHead.w * 0.48)) * uSize;
                vec2 head = p.xy - neck;
                float angle = uIdlePose.x * influence(uv, uIdleHead);
                float sn = sin(angle);
                float cs = cos(angle);
                p.xy = neck + vec2(cs * head.x - sn * head.y, sn * head.x + cs * head.y);
                float chest = uIdlePose.y * influence(uv, uIdleChest);
                p.y += chest;
                p.z += chest * 0.76;
                p.xy += uIdlePose.zw * influence(uv, uIdleHands);
                #ifdef FIGURE_IDLE_CLOTH
                    float hem = influence(uv, uClothHem);
                    float sleeveA = influence(uv, uClothSleeveA);
                    float sleeveB = influence(uv, uClothSleeveB);
                    float hemWave = sin(uTime * 1.2 - uv.x * 9.0 + uv.y * 3.1) * uClothWind;
                    float sleeveWave = (sleeveA * sin(uTime * 1.43 - uv.y * 8.0)
                        + sleeveB * sin(uTime * 1.27 + uv.y * 5.0 + 1.4)) * uClothWind;
                    p.x += hem * hemWave + sleeveWave * 0.72;
                    p.y += hem * hemWave * 0.19 + sleeveWave * 0.15;
                    p.z += hem * hemWave * 0.65 + sleeveWave * 0.54;
                #endif
            #endif
            #ifdef FIGURE_WIND
                float cloth = smoothstep(0.08, 0.21, uv.y) * (1.0 - smoothstep(0.52, 0.70, uv.y));
                float edge = smoothstep(0.10, 0.44, abs(uv.x - 0.5));
                float flutter = sin(uTime * 7.3 - uv.y * 11.0 - uv.x * 7.0);
                p.x += cloth * edge * uWindPose.x * (0.64 + flutter * 0.36);
                p.z += cloth * edge * uWindPose.x * flutter * 0.68;
                p.y -= uWindPose.z * smoothstep(0.04, 0.73, uv.y);

                vec2 anchor = (uCanopyPivot - 0.5) * uSize;
                anchor.y -= uWindPose.z;
                vec2 arm = p.xy - anchor;
                float angle = uWindPose.y * smoothstep(0.69, 0.86, uv.y);
                float sn = sin(angle);
                float cs = cos(angle);
                p.xy = anchor + vec2(arm.x * cs - arm.y * sn, arm.x * sn + arm.y * cs);
            #endif
            #ifdef FIGURE_WATERLINE
                vec3 world = (modelMatrix * vec4(p, 1.0)).xyz;
                float immersion = 1.0 - smoothstep(-0.44, 0.14, world.y - uWaterLevel);
                p.x += (sin(world.y * 19.0 + uTime * 1.5) + sin(world.z * 9.8 - uTime * 0.57)) * immersion * 0.025;
                vWaterPosition = (modelMatrix * vec4(p, 1.0)).xyz;
            #endif
            #ifdef FIGURE_SCENE_LIGHT
                vScenePosition = (modelMatrix * vec4(p, 1.0)).xyz;
            #endif
            vec3 n = normalize(vec3(-dx * uAmp / (2.0 * e.x * uSize.x), -dy * uAmp / (2.0 * e.y * uSize.y), 1.0));
            vec4 mv = modelViewMatrix * vec4(p, 1.0);
            vViewPos = mv.xyz;
            vNormalV = normalize(normalMatrix * n);
            gl_Position = projectionMatrix * mv;
        }
    `;

    const fragmentShader = `
        uniform sampler2D uMap;
        uniform float uOpacity;
        uniform vec3 uTint;
        uniform vec3 uLightDir;
        uniform vec3 uLightColor;
        uniform float uAmbient;
        uniform vec3 uRimColor;
        uniform float uRimAmt;
        uniform float uGlow;
        #ifdef FIGURE_GESTURE
            uniform sampler2D uGarment;
            uniform sampler2D uHandMask;
            uniform vec4 uHandPivots;
            uniform vec2 uHandAngles;
            uniform vec2 uSize;
            uniform float uGesture;
            uniform float uIdleWrist;

            vec2 handSource(vec2 dest, vec2 pivot, float angle) {
                vec2 p = (dest - pivot) * uSize;
                float cs = cos(angle);
                float sn = sin(angle);
                return pivot + vec2(cs * p.x + sn * p.y, -sn * p.x + cs * p.y) / uSize;
            }

            vec4 handOver(vec4 base, vec2 source, float side) {
                vec2 mask = texture2D(uHandMask, source).rg;
                vec4 hand = texture2D(uMap, source);
                float alpha = mix(mask.r, mask.g, side) * hand.a;
                return vec4(hand.rgb * alpha + base.rgb * (1.0 - alpha), alpha + base.a * (1.0 - alpha));
            }
        #endif
        #ifdef FIGURE_SCENE_LIGHT
            uniform vec3 uSceneLightPosition;
            uniform vec3 uSceneLightColor;
            uniform float uSceneLightPower;
            varying vec3 vScenePosition;
        #endif
        #ifdef FIGURE_WATERLINE
            uniform float uWaterLevel;
            uniform float uTime;
            varying vec3 vWaterPosition;
        #endif
        varying vec2 vUv;
        varying vec3 vNormalV;
        varying vec3 vViewPos;

        void main() {
            vec4 c = texture2D(uMap, vUv);
            #ifdef FIGURE_GESTURE
                float gesture = max(uGesture, uIdleWrist);
                if (gesture > 0.0 && vUv.x > 0.43 && vUv.x < 0.71 && vUv.y > 0.56 && vUv.y < 0.80) {
                    vec4 garment = texture2D(uGarment, vUv);
                    garment.rgb *= garment.a;
                    vec2 farHand = handSource(vUv, uHandPivots.zw, uHandAngles.y * gesture);
                    vec2 nearDest = vUv;
                    nearDest.y -= 0.015 * gesture * smoothstep(uHandPivots.y, uHandPivots.y + 0.1, vUv.y);
                    vec2 nearHand = handSource(nearDest, uHandPivots.xy, uHandAngles.x * gesture);
                    vec4 pose = handOver(handOver(garment, farHand, 1.0), nearHand, 0.0);
                    float blend = smoothstep(0.0, 0.14, gesture);
                    if (uIdleWrist > 0.0 && uGesture < 0.14) {
                        vec2 palms = texture2D(uHandMask, vUv).rg;
                        float moved = max(texture2D(uHandMask, nearHand).r, texture2D(uHandMask, farHand).g);
                        float handRegion = smoothstep(0.0, 0.35, max(max(palms.r, palms.g), moved));
                        blend *= mix(handRegion, 1.0, smoothstep(0.0, 0.14, uGesture));
                    }
                    vec4 blended = mix(vec4(c.rgb * c.a, c.a), pose, blend);
                    c = vec4(blended.rgb / max(blended.a, 0.001), blended.a);
                }
            #endif
            #ifdef FIGURE_WATERLINE
                vec2 soft = vec2(0.0037, 0.0026);
                vec4 bleed = c * 2.0;
                bleed += texture2D(uMap, vUv + vec2(soft.x, 0.0));
                bleed += texture2D(uMap, vUv - vec2(soft.x, 0.0));
                bleed += texture2D(uMap, vUv + vec2(0.0, soft.y));
                bleed += texture2D(uMap, vUv - vec2(0.0, soft.y));
                c = bleed / 6.0;
            #endif
            float a = c.a * uOpacity;
            if (a < 0.004) discard;
            vec3 n = normalize(vNormalV);
            vec3 toEye = normalize(-vViewPos);
            if (dot(n, toEye) < 0.0) n = -n;
            float diff = max(dot(n, normalize(uLightDir)), 0.0);
            vec3 lit = c.rgb * uTint * (uAmbient + uLightColor * diff);
            float fres = pow(1.0 - max(dot(n, toEye), 0.0), 2.6);
            lit += uRimColor * fres * uRimAmt;
            lit += c.rgb * uGlow;
            #ifdef FIGURE_SCENE_LIGHT
                vec3 fromLight = vScenePosition - uSceneLightPosition;
                float pool = exp(-dot(fromLight, fromLight) * 1.9) * uSceneLightPower;
                lit += uSceneLightColor * pool * (vec3(0.025) + c.rgb * 0.7);
            #endif
            #ifdef FIGURE_WATERLINE
                float swell = sin(vWaterPosition.x * 5.4 + vWaterPosition.z * 9.8 - uTime * 0.57) * 0.048
                    + sin(vWaterPosition.x * 10.0 + uTime * 1.16) * 0.026;
                float height = vWaterPosition.y - uWaterLevel - swell;
                float air = smoothstep(-0.39, 0.23, height);
                float depth = smoothstep(-1.3, -0.17, height);
                float shimmer = 0.5 + 0.5 * sin(vWaterPosition.x * 17.0 + vWaterPosition.y * 25.0 - uTime * 1.2);
                vec3 throughWater = mix(lit * vec3(0.35, 0.53, 0.83), vec3(0.12, 0.23, 0.49), 0.44);
                lit = mix(throughWater, lit, air);
                lit += vec3(0.13, 0.27, 0.52) * exp(-abs(height) * 11.0) * (0.42 + shimmer * 0.58);
                a *= mix(depth * (0.21 + shimmer * 0.14), 0.64, air);
            #endif
            gl_FragColor = vec4(lit, a);
            #include <colorspace_fragment>
        }
    `;

    function figure(options) {
        const {
            layers,
            width = 3,
            segments = lowPower ? 64 : 128,
            sway = 0.012,
            swayFreq = 0.7,
            breath = 0.012,
            tint = '#ffffff',
            lightDir = [0.35, 0.45, 0.82],
            lightColor = '#ffffff',
            lightIntensity = 0.55,
            ambient = 0.72,
            rim = '#ffffff',
            rimAmt = 0.22,
            glow = 0,
            opacity = 1,
            order = 20
        } = options;

        const group = new THREE.Group();
        const materials = [];
        let height = options.height;
        layers.forEach((layer, index) => {
            const map = texture(layer.color, true);
            const depth = texture(layer.depth, false);
            const aspect = layer.aspect ?? options.aspect ?? 1;
            const w = layer.width || width;
            const h = w / aspect;
            if (height == null) height = h;
            const geo = new THREE.PlaneGeometry(w, h, segments, Math.max(8, Math.round(segments / aspect)));
            const gesture = layer.gesture;
            const idle = layer.idleMotion;
            const cloth = idle?.cloth;
            const material = new THREE.ShaderMaterial({
                transparent: true,
                depthWrite: false,
                side: THREE.DoubleSide,
                defines: {
                    ...(layer.canopyPivot && { FIGURE_WIND: 1 }),
                    ...(gesture && { FIGURE_GESTURE: 1 }),
                    ...(idle && { FIGURE_IDLE_POSE: 1 }),
                    ...(cloth && { FIGURE_IDLE_CLOTH: 1 }),
                    ...(layer.waterline && { FIGURE_WATERLINE: 1 }),
                    ...(layer.sceneLight && { FIGURE_SCENE_LIGHT: 1 })
                },
                uniforms: {
                    uMap: { value: map },
                    uDepth: { value: depth },
                    uAmp: { value: layer.amp ?? 0.32 },
                    uSize: { value: new THREE.Vector2(w, h) },
                    uTime: { value: 0 },
                    uSway: { value: layer.sway ?? sway },
                    uSwayFreq: { value: layer.swayFreq ?? swayFreq },
                    uSwayPhase: { value: layer.swayPhase ?? index * 1.7 },
                    uPulse: { value: 0 },
                    uBreath: { value: layer.breath ?? breath },
                    uMotionAnchor: { value: new THREE.Vector2(...(layer.motionAnchor ?? [0.5, 0.5])) },
                    uMotionOffset: { value: new THREE.Vector3() },
                    ...(idle && {
                        uIdleHead: { value: new THREE.Vector4(...idle.head) },
                        uIdleChest: { value: idle.chest ? new THREE.Vector4(...idle.chest) : new THREE.Vector4(0, 0, 1, 1) },
                        uIdleHands: { value: idle.hands ? new THREE.Vector4(...idle.hands) : new THREE.Vector4(0, 0, 1, 1) },
                        uIdlePose: { value: new THREE.Vector4() }
                    }),
                    ...(cloth && {
                        uClothHem: { value: new THREE.Vector4(...cloth.hem) },
                        uClothSleeveA: { value: new THREE.Vector4(...cloth.sleeves[0]) },
                        uClothSleeveB: { value: new THREE.Vector4(...cloth.sleeves[1]) },
                        uClothWind: { value: 0 }
                    }),
                    ...(layer.canopyPivot && {
                        uCanopyPivot: { value: new THREE.Vector2(...layer.canopyPivot) },
                        uWindPose: { value: new THREE.Vector3() }
                    }),
                    uOpacity: { value: opacity },
                    uTint: { value: new THREE.Color(tint) },
                    uLightDir: { value: new THREE.Vector3().fromArray(lightDir).normalize() },
                    uLightColor: { value: new THREE.Color(lightColor).multiplyScalar(lightIntensity) },
                    uAmbient: { value: ambient },
                    uRimColor: { value: new THREE.Color(rim) },
                    uRimAmt: { value: rimAmt },
                    uGlow: { value: layer.glow ?? glow },
                    ...(layer.sceneLight && {
                        uSceneLightPosition: { value: new THREE.Vector3() },
                        uSceneLightColor: { value: new THREE.Color(layer.sceneLight) },
                        uSceneLightPower: { value: 0 }
                    }),
                    ...(layer.waterline && { uWaterLevel: { value: 0 } }),
                    ...(gesture && {
                        uGarment: { value: texture(gesture.garment, true) },
                        uHandMask: { value: texture(gesture.mask, false) },
                        uHandPivots: { value: new THREE.Vector4(...gesture.pivots) },
                        uHandAngles: { value: new THREE.Vector2(...gesture.angles) },
                        uGesture: { value: 0 },
                        uIdleWrist: { value: 0 }
                    })
                },
                vertexShader,
                fragmentShader
            });
            const mesh = new THREE.Mesh(geo, material);
            mesh.position.z = layer.z || 0;
            mesh.renderOrder = order + index;
            mesh.frustumCulled = false;
            group.add(mesh);
            materials.push(material);
        });

        let pulse = 0;
        const floats = layers.map((layer, index) => ({
            mesh: group.children[index],
            baseY: group.children[index].position.y,
            baseZ: group.children[index].position.z,
            baseRot: group.children[index].rotation.z,
            amp: layer.float?.amp ?? 0,
            freq: layer.float?.freq ?? 0.6,
            rot: layer.float?.rot ?? 0,
            phase: layer.float?.phase ?? index * 1.9
        }));
        return {
            group,
            height,
            update(dt, t) {
                pulse *= Math.exp(-dt * 2.4);
                for (const m of materials) {
                    m.uniforms.uTime.value = t;
                    m.uniforms.uPulse.value = pulse;
                }
                for (const f of floats) {
                    if (!f.amp) continue;
                    f.mesh.position.y = f.baseY + Math.sin(t * f.freq + f.phase) * f.amp;
                    f.mesh.position.z = f.baseZ + Math.cos(t * f.freq * 0.7 + f.phase) * f.amp * 0.5;
                    f.mesh.rotation.z = f.baseRot + Math.sin(t * f.freq * 0.8 + f.phase * 1.3) * f.rot;
                }
            },
            impulse(v = 1) { pulse = Math.max(pulse, v); },
            moveLayer(index, x, y, z) { materials[index].uniforms.uMotionOffset.value.set(x, y, z); },
            setWindPose(index, cloth, canopy, crouch) { materials[index].uniforms.uWindPose.value.set(cloth, canopy, crouch); },
            setGesture(index, progress, idleWrist = 0) {
                materials[index].uniforms.uGesture.value = progress;
                materials[index].uniforms.uIdleWrist.value = idleWrist;
            },
            setIdlePose(index, headTilt, breathLift, handX, handY) {
                materials[index].uniforms.uIdlePose.value.set(headTilt, breathLift, handX, handY);
            },
            setClothWind(index, strength) { materials[index].uniforms.uClothWind.value = strength; },
            setSceneLight(index, position, power) {
                const { uSceneLightPosition, uSceneLightPower } = materials[index].uniforms;
                uSceneLightPosition.value.copy(position);
                uSceneLightPower.value = power;
            },
            setWaterLevel(index, height) { materials[index].uniforms.uWaterLevel.value = height; },
            setOpacity(v) { for (const m of materials) m.uniforms.uOpacity.value = v; },
            setGlow(v) { for (const m of materials) m.uniforms.uGlow.value = v; },
            setTint(color) { for (const m of materials) m.uniforms.uTint.value.set(color); },
            setLight(color, intensity) {
                for (const m of materials) m.uniforms.uLightColor.value.set(color).multiplyScalar(intensity);
            }
        };
    }

    return { figure };
}
