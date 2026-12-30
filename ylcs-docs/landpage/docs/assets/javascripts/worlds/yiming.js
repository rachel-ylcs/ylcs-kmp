export function createYimingWorld(c) {
    const { kit, THREE, lowPower, basePath, makeTexture, dotTexture, easeOut, flat, add, group, screenLayer, makeFalling, makeBackdrop } = c;
    const g0 = new THREE.Group();
    g0.position.set(0, 1.95, 0);
    const core = group(g0, -0.38, -0.05, 0);
    core.scale.setScalar(1.5);

    const backdrop = makeBackdrop({
        top: '#f6f4ef', mid: '#efece5', bottom: '#e2ded6', accent: '#ffffff',
        seed: 12.2, cloud: 0.3, vignette: 0.16, horizonY: 0.1
    });
    g0.add(backdrop.mesh);

    const passTexture = new THREE.TextureLoader().load(basePath + 'yiming-mountain-pass.webp');
    passTexture.colorSpace = THREE.SRGBColorSpace;
    passTexture.anisotropy = 4;
    const pass = screenLayer(passTexture, { order: -4 });
    g0.add(pass);
    const cutTexture = makeTexture(1024, 640, (ctx, w, h) => {
        ctx.scale(w, h);
        const passage = ctx.createLinearGradient(0.1, 0.7, 0.96, 0.29);
        passage.addColorStop(0, 'rgba(246,219,180,0)');
        passage.addColorStop(0.3, 'rgba(247,226,196,0.13)');
        passage.addColorStop(0.54, 'rgba(255,250,230,0.85)');
        passage.addColorStop(0.72, 'rgba(250,223,186,0.58)');
        passage.addColorStop(1, 'rgba(244,214,177,0)');
        ctx.fillStyle = passage;
        ctx.beginPath();
        ctx.moveTo(0.06, 0.78);
        ctx.bezierCurveTo(0.39, 0.67, 0.53, 0.42, 0.98, 0.22);
        ctx.bezierCurveTo(0.58, 0.54, 0.44, 0.72, 0.06, 0.78);
        ctx.fill();
    });
    const lensCut = screenLayer(cutTexture, { order: 49, opacity: 0 });
    g0.add(lensCut);

    const mistTexture = makeTexture(480, 128, (ctx, w, h) => {
        for (let i = 0; i < 9; i++) {
            const x = w * (0.12 + i * 0.092);
            const y = h * (0.45 + Math.sin(i * 1.8) * 0.15);
            const size = 55 + Math.sin(i * 2.5) * 17;
            const puff = ctx.createRadialGradient(x, y, 0, x, y, size);
            puff.addColorStop(0, 'rgba(255,255,255,0.24)');
            puff.addColorStop(0.4, 'rgba(255,255,255,0.13)');
            puff.addColorStop(1, 'rgba(255,255,255,0)');
            ctx.fillStyle = puff;
            ctx.fillRect(x - size, y - size, size * 2, size * 2);
        }
    });
    const mistSheets = [
        { x: -2.8, y: -1.67, z: -5.8, width: 15.5, height: 1.24, opacity: 0.48 },
        { x: 1.8, y: -1.94, z: -3.8, width: 10.2, height: 0.85, opacity: 0.30 },
        { x: -0.85, y: -1.79, z: 1.0, width: 4.8, height: 0.55, opacity: 0.58 },
        { x: 0.74, y: -1.97, z: 1.9, width: 5.8, height: 0.74, opacity: 0.43 }
    ].map((layer, index) => {
        const mesh = add(new THREE.Mesh(new THREE.PlaneGeometry(layer.width, layer.height),
            flat('#e4dcd1', { map: mistTexture, transparent: true, depthWrite: false })),
            core, layer.x, layer.y, layer.z);
        mesh.renderOrder = index >= 2 ? 35 + index : 5 + index;
        return { ...layer, mesh };
    });

    const groundTex = makeTexture(256, 128, (ctx, w, h) => {
        ctx.save();
        ctx.scale(w, h);
        const shadow = ctx.createRadialGradient(0.5, 0.5, 0, 0.5, 0.5, 0.49);
        shadow.addColorStop(0, 'rgba(18,15,16,0.7)');
        shadow.addColorStop(0.46, 'rgba(18,15,16,0.40)');
        shadow.addColorStop(1, 'rgba(18,15,16,0)');
        ctx.fillStyle = shadow;
        ctx.fillRect(0, 0, 1, 1);
        ctx.restore();
    });

    const FIG_W = 2.48;
    const FIG_H = FIG_W * 896 / 654;
    const FIG_Y = -0.18;
    const FEET_Y = FIG_Y + (0.5 - 875 / 896) * FIG_H;
    const GRIP_U = 276 / 654;
    const GRIP_V = 1 - 380 / 896;

    const ground = add(new THREE.Mesh(new THREE.PlaneGeometry(2.46, 1.24), flat('#ffffff', { map: groundTex, transparent: true, opacity: 0.82, depthWrite: false })), core, 0.1, FEET_Y - 0.04, 0.08);
    ground.rotation.x = -Math.PI / 2;
    ground.renderOrder = 6;

    const figG = group(core, 0, FIG_Y, 0);
    const fig = kit.figure({
        layers: [
            { color: 'yiming-ink.webp', depth: 'yiming-ink-depth.webp', amp: 0.18, motionAnchor: [GRIP_U, GRIP_V], sceneLight: '#ffdeae' }
        ],
        width: FIG_W, aspect: 654 / 896, segments: 128, sway: 0.012, swayFreq: 0.7, breath: 0.012,
        tint: '#f0e8d9', rim: '#dcc9b2', rimAmt: 0.10,
        lightDir: [0.62, 0.47, 0.64], lightColor: '#f1dec8', lightIntensity: 0.33, ambient: 0.78, order: 20
    });
    figG.add(fig.group);
    const echoes = [0.066, 0.132].map((delay, index) => {
        const echo = kit.figure({
            layers: [{ color: 'yiming-ink.webp', depth: 'yiming-ink-depth.webp', amp: 0.05 }],
            width: FIG_W, aspect: 654 / 896, segments: 20, sway: 0, breath: 0,
            tint: '#a3988c', ambient: 0.79, lightIntensity: 0.14, rimAmt: 0, order: 18 + index
        });
        echo.group.visible = false;
        core.add(echo.group);
        return { echo, delay };
    });

    // Footfalls follow ridgelines in the painting, with a tighter route for its portrait crop.
    const mountainRoute = [
        { at: 0, height: 0, distance: 0, rise: 0 },
        { at: 0.77, wide: [0.349, 0.439], narrow: [0.573, 0.533], height: 0.14, distance: 15.2, rise: 0.11 },
        { at: 1.49, wide: [0.463, 0.244], narrow: [0.609, 0.404], height: 0.078, distance: 21, rise: 0.092 },
        { at: 2.24, wide: [0.569, 0.477], narrow: [0.683, 0.527], height: 0.12, distance: 17, rise: 0.067 },
        { at: 3.0, wide: [0.818, 0.394], narrow: [0.713, 0.597], height: 0.143, distance: 14.1, rise: 0.108 },
        { at: 3.78, wide: [0.744, 0.665], narrow: [0.622, 0.679], height: 0.21, distance: 11.4, rise: 0.114 },
        { at: 4.58, height: 0, distance: 0, rise: 0.14 }
    ];
    const runDuration = mountainRoute.at(-1).at;
    const home = new THREE.Vector3(0, FIG_Y, 0);
    const viewHome = new THREE.Vector3();
    const viewPoint = new THREE.Vector3();
    const sightline = new THREE.Vector3();
    const viewForward = new THREE.Vector3();
    const fromPoint = new THREE.Vector2();
    const toPoint = new THREE.Vector2();
    let flying = -1;

    const BLADE_S = 0.771;
    const BLADE_W = 439 * BLADE_S * (FIG_W / 654);
    const BLADE_H = 768 * BLADE_S * (FIG_W / 654);
    const BLADE_ANG = 0.70;
    const AX = Math.sin(BLADE_ANG);
    const AY = -Math.cos(BLADE_ANG);
    const HAND_X = (GRIP_U - 0.5) * FIG_W;
    const HAND_Y = (GRIP_V - 0.5) * FIG_H;
    const GRIP_X = (223 / 439 - 0.5) * BLADE_W;
    const GRIP_Y = (0.5 - 130 / 768) * BLADE_H;
    const GUARD_D = (216 - 130) / 768 * BLADE_H;
    const TIP_D = (735 - 130) / 768 * BLADE_H;
    const DRAW_DIST = 0.48;
    const STRIKE = 0.58;
    const DRAW_END = 2.15;

    const bladeG = group(figG, HAND_X, HAND_Y, 0.45);
    bladeG.rotation.z = BLADE_ANG;
    const bladeFig = kit.figure({
        layers: [
            { color: 'yiming-blade.webp', depth: 'yiming-blade-depth.webp', amp: 0.25, z: 0 }
        ],
        width: BLADE_W, aspect: 439 / 768, segments: 96, sway: 0.004, swayFreq: 0.9, breath: 0.004,
        tint: '#ffffff', rim: '#ffffff', rimAmt: 0.3,
        lightDir: [0.35, 0.45, 0.82], lightColor: '#ffffff', lightIntensity: 0.7, ambient: 0.66, order: 30
    });
    bladeFig.group.position.set(-GRIP_X, -GRIP_Y, 0);
    bladeG.add(bladeFig.group);

    const trailN = 18;
    const trailOuter = Array.from({ length: trailN }, () => new THREE.Vector3());
    const trailInner = Array.from({ length: trailN }, () => new THREE.Vector3());
    const trailPositions = new THREE.BufferAttribute(new Float32Array(trailN * 6), 3).setUsage(THREE.DynamicDrawUsage);
    const trailUvs = new THREE.BufferAttribute(new Float32Array(trailN * 4), 2).setUsage(THREE.DynamicDrawUsage);
    const trailIndices = [];
    for (let i = 0; i < trailN - 1; i++) {
        const a = i * 2;
        trailIndices.push(a, a + 1, a + 2, a + 1, a + 3, a + 2);
    }
    const trailGeometry = new THREE.BufferGeometry();
    trailGeometry.setAttribute('position', trailPositions);
    trailGeometry.setAttribute('uv', trailUvs);
    trailGeometry.setIndex(trailIndices);
    trailGeometry.setDrawRange(0, 0);
    const trailUniforms = { uAlpha: { value: 0 } };
    const trail = new THREE.Mesh(trailGeometry, new THREE.ShaderMaterial({
        transparent: true,
        depthWrite: false,
        side: THREE.DoubleSide,
        uniforms: trailUniforms,
        vertexShader: `
            varying vec2 vUv;
            void main() {
                vUv = uv;
                gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
            }
        `,
        fragmentShader: `
            uniform float uAlpha;
            varying vec2 vUv;
            void main() {
                float edgeDistance = (vUv.x - 0.90) * 16.0;
                float edge = exp(-edgeDistance * edgeDistance);
                float grain = 0.58 + 0.42 * sin(vUv.y * 71.0 + sin(vUv.x * 43.0));
                float body = sin(vUv.x * 3.14159) * 0.58;
                vec3 ink = mix(vec3(0.018, 0.009, 0.012), vec3(0.52, 0.078, 0.052), smoothstep(0.25, 0.86, vUv.x));
                vec3 color = mix(ink, vec3(1.0, 0.82, 0.60), edge);
                gl_FragColor = vec4(color, (body * grain + edge * 0.78) * uAlpha * smoothstep(0.0, 0.38, vUv.y));
                #include <colorspace_fragment>
            }
        `
    }));
    trail.renderOrder = 45;
    trail.frustumCulled = false;
    core.add(trail);
    let trailCount = 0;

    function sampleBladeTrail() {
        trailOuter.push(trailOuter.shift());
        trailInner.push(trailInner.shift());
        core.worldToLocal(bladeG.localToWorld(trailOuter[trailN - 1].set(0, -TIP_D * 0.98, 0.09)));
        core.worldToLocal(bladeG.localToWorld(trailInner[trailN - 1].set(0, -TIP_D * 0.60, 0.07)));
        trailCount = Math.min(trailN, trailCount + 1);
        for (let i = 0; i < trailCount; i++) {
            const source = trailN - trailCount + i;
            const outer = trailOuter[source];
            const inner = trailInner[source];
            const age = i / Math.max(1, trailCount - 1);
            trailPositions.setXYZ(i * 2, inner.x, inner.y, inner.z);
            trailPositions.setXYZ(i * 2 + 1, outer.x, outer.y, outer.z);
            trailUvs.setXY(i * 2, 0, age);
            trailUvs.setXY(i * 2 + 1, 1, age);
        }
        trailPositions.needsUpdate = true;
        trailUvs.needsUpdate = true;
        trailGeometry.setDrawRange(0, (trailCount - 1) * 6);
    }

    const steelGlint = new THREE.Sprite(new THREE.SpriteMaterial({
        map: dotTexture, color: '#fff2e6', transparent: true, opacity: 0,
        depthWrite: false, depthTest: false, blending: THREE.AdditiveBlending
    }));
    steelGlint.renderOrder = 48;
    steelGlint.position.set(0, -TIP_D * 0.91, 0.3);
    bladeG.add(steelGlint);

    const burstN = lowPower ? 40 : 84;
    const bPos = new Float32Array(burstN * 3);
    const bCol = new Float32Array(burstN * 3);
    const bVel = new Float32Array(burstN * 3);
    const inkColor = new THREE.Color('#0c0d10');
    const redColor = new THREE.Color('#c8231c');
    for (let i = 0; i < burstN; i++) (i % 4 === 0 ? redColor : inkColor).toArray(bCol, i * 3);
    const burstGeo = new THREE.BufferGeometry();
    burstGeo.setAttribute('position', new THREE.BufferAttribute(bPos, 3));
    burstGeo.setAttribute('color', new THREE.BufferAttribute(bCol, 3));
    const burstMat = new THREE.PointsMaterial({
        size: 0.13, map: dotTexture, vertexColors: true, transparent: true, opacity: 0,
        depthWrite: false, toneMapped: false, fog: false
    });
    const burst = new THREE.Points(burstGeo, burstMat);
    burst.frustumCulled = false;
    burst.renderOrder = 42;
    core.add(burst);

    const inks = makeFalling({
        count: lowPower ? 34 : 68, yMin: -2.4, ySpan: 4.8, spreadX: 2.6, centerX: 0.1,
        zMin: -1.4, zSpan: 2.2, colors: ['#0c0d10', '#3a3b42'], size: 3.2, opacity: 0.6,
        speedMin: 0.2, speedMax: 0.7, swayX: 0.4, swayZ: 0.16, fall: -1
    });
    core.add(inks.points);
    const reds = makeFalling({
        count: lowPower ? 24 : 54, yMin: -2.4, ySpan: 4.8, spreadX: 2.4, centerX: 0.1,
        zMin: -1.2, zSpan: 2.0, colors: ['#c8231c', '#e0432f'], size: 3.2, opacity: 0.8,
        speedMin: 0.18, speedMax: 0.55, swayX: 0.36, swayZ: 0.14, fall: -1, flicker: 0.2
    });
    core.add(reds.points);

    const look = {
        bg: 0xf2f0ea, fog: 0xf0ede6, fogDensity: 0.002,
        hemiSky: 0xffffff, hemiGround: 0xd8d4cc, hemiIntensity: 1,
        moonColor: 0xffffff, moonIntensity: 0.9,
        fillColor: 0xffffff, fillIntensity: 0.5,
        exposure: 1.0
    };

    let enterE = 1;
    let qi = 0;
    let inkWave = 0;
    let drawT = -1;
    let burstLife = 0;

    const glintPosition = new THREE.Vector3();
    const burstPoint = new THREE.Vector3();
    const bladeDirection = new THREE.Vector3();
    const bladeGrip = new THREE.Vector3();

    function strikeForce(age) {
        return age >= 0 && age < 0.5 ? Math.exp(-age * 9) * (1 - THREE.MathUtils.smoothstep(age, 0.34, 0.5)) : 0;
    }

    function activate() {
        flying = -1;
        drawT = -1;
        figG.scale.setScalar(1);
        fig.setOpacity(1);
        echoes.forEach(({ echo }) => { echo.group.visible = false; });
        qi = 0;
        inkWave = 0;
        burstLife = 0;
        trailCount = 0;
        trailGeometry.setDrawRange(0, 0);
    }

    function kickCamera(camera) {
        if (flying >= 0) {
            camera.updateMatrixWorld();
            mountMountainRun(camera);
        }
        const age = drawT - STRIKE;
        const force = strikeForce(age);
        if (!force) return;
        camera.rotateY((Math.cos(age * 61) - Math.sin(age * 34) * 0.45) * force * 0.022);
        camera.rotateX(Math.cos(age * 74) * force * -0.009);
        camera.rotateZ(Math.cos(age * 56) * force * 0.011);
    }

    function mountMountainRun(camera) {
        const narrow = camera.aspect < 0.8;
        const chapter = pass.material.uniforms.uFrame.value;
        const tangent = Math.tan(THREE.MathUtils.degToRad(camera.fov * 0.5));
        core.localToWorld(viewHome.copy(home));
        camera.getWorldDirection(viewForward);
        const distance = viewPoint.copy(viewHome).sub(camera.position).dot(viewForward);
        const homeHalfHeight = FIG_H * core.scale.y / (2 * tangent * distance);
        viewHome.project(camera);

        function waypoint(point, target) {
            const ridge = narrow ? point.narrow : point.wide;
            if (!ridge) return target.set(viewHome.x, viewHome.y - homeHalfHeight * 0.96);
            const x = 2 * (ridge[0] - chapter.z) / chapter.x - 1;
            return target.set(THREE.MathUtils.clamp(x, -0.84, 0.84), 2 * (1 - ridge[1] - chapter.w) / chapter.y - 1);
        }

        function place(object, time) {
            const next = mountainRoute.findIndex(point => point.at > time);
            const from = mountainRoute[next - 1];
            const to = mountainRoute[next];
            const p = (time - from.at) / (to.at - from.at);
            const travel = THREE.MathUtils.smoothstep(p, 0.06, 0.92);
            waypoint(from, fromPoint);
            waypoint(to, toPoint);
            const arch = Math.sin(travel * Math.PI);
            const height = THREE.MathUtils.lerp(from.height || homeHalfHeight, to.height || homeHalfHeight, travel);
            const depth = THREE.MathUtils.lerp(from.distance || distance, to.distance || distance, travel);
            viewPoint.set(
                THREE.MathUtils.lerp(fromPoint.x, toPoint.x, travel),
                THREE.MathUtils.lerp(fromPoint.y, toPoint.y, travel) + arch * to.rise * 2 + height * 0.96,
                0.5
            ).unproject(camera);
            sightline.copy(viewPoint).sub(camera.position).normalize();
            viewPoint.copy(camera.position).addScaledVector(sightline, depth / sightline.dot(viewForward));
            core.worldToLocal(object.position.copy(viewPoint));
            object.scale.setScalar(height * 2 * tangent * depth / (FIG_H * core.scale.y));
            object.quaternion.copy(camera.quaternion);
            object.rotateZ(-Math.sign(toPoint.x - fromPoint.x) * arch * 0.34);
            return arch;
        }

        const arc = place(figG, flying);
        const mist = Math.sin(flying * 3.9 + 0.5) ** 8;
        const envelope = Math.sin(flying / runDuration * Math.PI) ** 0.7;
        fig.setOpacity(1 - envelope * (0.20 + arc * 0.31 + mist * 0.16));
        echoes.forEach(({ echo, delay }, index) => {
            echo.group.visible = flying > delay && arc > 0.08;
            if (echo.group.visible) {
                place(echo.group, flying - delay);
                echo.setOpacity(arc * (index === 0 ? 0.27 : 0.12));
            }
        });
    }

    function seedBurst() {
        core.worldToLocal(bladeG.localToWorld(bladeGrip.set(0, 0, 0)));
        core.worldToLocal(bladeG.localToWorld(bladeDirection.set(0, -1, 0)));
        bladeDirection.sub(bladeGrip).normalize();
        for (let i = 0; i < burstN; i++) {
            const k = i * 3;
            const d = GUARD_D + Math.random() * (TIP_D - GUARD_D);
            const side = Math.random() < 0.5 ? -1 : 1;
            const spread = 0.5 + Math.random() * 1.9;
            const along = 0.5 + Math.random() * 1.6;
            burstPoint.copy(bladeGrip).addScaledVector(bladeDirection, d);
            bPos[k] = burstPoint.x;
            bPos[k + 1] = burstPoint.y;
            bPos[k + 2] = burstPoint.z;
            bVel[k] = bladeDirection.x * along - bladeDirection.y * side * spread;
            bVel[k + 1] = bladeDirection.y * along + bladeDirection.x * side * spread;
            bVel[k + 2] = bladeDirection.z * along + (Math.random() - 0.5) * 0.8;
        }
        burstGeo.attributes.position.needsUpdate = true;
    }

    function enter(p) { enterE = p; }
    function triggerDraw() {
        flying = 0;
        qi = 0;
        burstLife = 0;
        trailCount = 0;
        trailGeometry.setDrawRange(0, 0);
        fig.impulse(0.25);
    }


    function update(dt, t) {
        const ent = easeOut(enterE);
        backdrop.uniforms.uTime.value = t;
        const aspect = window.innerWidth / Math.max(1, window.innerHeight);
        const narrow = aspect < 0.8;
        const crop = narrow ? 0.75 : 0.94;
        const width = Math.min(1, aspect / 1.5) * crop;
        const height = Math.min(1, 1.5 / aspect) * crop;
        const center = narrow ? 0.64 : 0.5;
        core.position.y = narrow ? -0.13 : -0.22;
        inks.uniforms.uTime.value = t;
        reds.uniforms.uTime.value = t;
        fig.update(dt, t);
        bladeFig.update(dt, t);

        if (flying >= 0) {
            flying += dt;
            if (flying >= runDuration) {
                flying = -1;
                drawT = 0;
                fig.setOpacity(1);
                echoes.forEach(({ echo }) => { echo.group.visible = false; });
            }
        }

        qi *= Math.exp(-dt * 2.4);
        inkWave *= Math.exp(-dt * 1.4);
        let landed = false;
        if (drawT >= 0) {
            const previous = drawT;
            drawT += dt;
            if (previous < STRIKE && drawT >= STRIKE) {
                qi = 1;
                inkWave = 1.2;
                burstLife = 1.1;
                landed = true;
                fig.impulse(0.62);
                bladeFig.impulse(0.7);
            }
            if (drawT > DRAW_END) drawT = -1;
        }

        const anticipation = THREE.MathUtils.smoothstep(drawT, 0, 0.35);
        const draw = THREE.MathUtils.smoothstep(drawT, 0.33, STRIKE - 0.03);
        const cut = THREE.MathUtils.smoothstep(drawT, STRIKE - 0.06, STRIKE + 0.22);
        const settle = 1 - THREE.MathUtils.smoothstep(drawT, 1.2, DRAW_END);
        const windup = anticipation * (1 - draw);
        const followThrough = cut * settle;
        const bladeOut = draw * settle;
        const idle = Math.sin(t * 1.65);
        const surge = THREE.MathUtils.smoothstep(drawT, 0.40, STRIKE + 0.18) * settle;
        figG.scale.setScalar(1);
        figG.position.set(windup * 0.15 - followThrough * 0.21 + surge * 0.36,
            FIG_Y - windup * 0.09 + surge * 0.19 + idle * 0.006, surge * 1.85);
        figG.rotation.set(-windup * 0.045 - surge * 0.12, -windup * 0.10 + followThrough * 0.21 + idle * 0.018, -windup * 0.065 + followThrough * 0.085);

        const age = drawT - STRIKE;
        const shake = age >= 0 ? Math.exp(-age * 12) * 0.025 : 0;
        const gripX = -AX * DRAW_DIST * bladeOut + followThrough * 0.12 + Math.sin(age * 71) * shake;
        const gripY = -AY * DRAW_DIST * bladeOut - followThrough * 0.22 + Math.cos(age * 58) * shake * 0.54;
        const gripZ = bladeOut * 0.16;
        fig.moveLayer(0, gripX, gripY, gripZ);
        bladeG.position.set(HAND_X + gripX, HAND_Y + gripY, 0.36 + gripZ);
        bladeG.rotation.set(-1.05 * followThrough, -0.78 * bladeOut, BLADE_ANG - bladeOut * 1.45 + followThrough * 2.08 + Math.sin(age * 54) * shake);
        bladeFig.setOpacity(THREE.MathUtils.smoothstep(bladeOut, 0.04, 0.58));
        bladeFig.setGlow(bladeOut * 0.25 + shake * 2.5);
        const glint = age >= 0 ? Math.exp(-age * 13) : 0;
        steelGlint.material.opacity = glint * 0.95;
        steelGlint.scale.set(0.4 + glint * 0.52, 0.24 + glint * 0.17, 1);
        steelGlint.getWorldPosition(glintPosition);
        fig.setSceneLight(0, glintPosition, glint * 0.65);
        if (dt > 0 && age > -0.13 && age < 0.34) sampleBladeTrail();
        trailUniforms.uAlpha.value = age > -0.13 ? (1 - THREE.MathUtils.smoothstep(age, 0.10, 0.74)) * 0.88 : 0;
        if (landed) seedBurst();

        const recoil = strikeForce(age);
        const cutLight = recoil * Math.min(1, age / 0.042);
        lensCut.material.uniforms.uOpacity.value = Math.max(0, cutLight) * 0.74;
        lensCut.material.uniforms.uFrame.value.set(1, 1, recoil * 0.04, -recoil * 0.03);
        const left = Math.min(1 - width, Math.max(0, center - width * 0.5));
        pass.material.uniforms.uFrame.value.set(width, height,
            THREE.MathUtils.clamp(left + Math.sin(age * 61) * recoil * 0.013, 0, 1 - width),
            THREE.MathUtils.clamp((1 - height) * 0.10 + Math.cos(age * 74) * recoil * 0.006, 0, 1 - height));
        const gust = age >= 0 ? (1 - Math.exp(-age * 12)) * Math.exp(-age * 2.6) : 0;
        mistSheets.forEach(({ mesh, x, y, opacity }, index) => {
            const phase = t * (0.38 + index * 0.09) + index * 2.1;
            const drift = Math.sin(phase) * (0.30 + index * 0.13);
            mesh.position.x = x + drift + gust * (0.65 + index * 0.3);
            mesh.position.y = y + Math.sin(phase * 0.81) * 0.04 + gust * (index >= 2 ? 0.38 : 0.08);
            mesh.scale.y = 1 + gust * (index >= 2 ? 0.82 : 0.24);
            mesh.material.opacity = opacity * (0.74 + Math.sin(phase + 1.3) * 0.14 + gust * 0.7);
        });
        ground.position.x = 0.1 + figG.position.x;
        ground.position.z = 0.08 + figG.position.z;
        ground.material.opacity = flying >= 0 ? 0.62 * Math.max(0, 1 - flying * 5) : 0.86 - surge * 0.31;

        if (burstLife > 0) {
            burstLife = Math.max(0, burstLife - dt);
            const drag = Math.exp(-dt * 3.2);
            for (let i = 0; i < burstN; i++) {
                const k = i * 3;
                bVel[k] *= drag;
                bVel[k + 1] = bVel[k + 1] * drag - dt * 1.1;
                bVel[k + 2] *= drag;
                bPos[k] += bVel[k] * dt;
                bPos[k + 1] += bVel[k + 1] * dt;
                bPos[k + 2] += bVel[k + 2] * dt;
            }
            burstGeo.attributes.position.needsUpdate = true;
        }
        burstMat.opacity = Math.min(1, burstLife / 0.5) * 0.92;

        inks.uniforms.uBoost.value = 1 + inkWave * 1.6;
        inks.uniforms.uOpacity.value = (0.5 + inkWave * 0.3) * (0.4 + 0.6 * ent);
        reds.uniforms.uBoost.value = 1 + qi * 1.4;
        reds.uniforms.uOpacity.value = (0.6 + qi * 0.35) * (0.4 + 0.6 * ent);
    }

    return {
        group: g0, look, update, activate, kickCamera, enter, actions: [triggerDraw],
        sky: { zenith: '#f6f4ef', horizon: '#e2ded6' },
        mist: { flash: 1.3, flashWidth: 0.16, tintMix: 0.5, spark: 1.0 },
        dive: { depth: 1.05, drop: 0.12, side: 0, roll: -0.03 },
        distWide: 1.0, distNarrow: 1.18, targetWide: 1.5, targetNarrow: 1.62
    };
}
