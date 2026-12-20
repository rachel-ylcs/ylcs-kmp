/**
 * 银临茶舍 · 章节世界
 * 听 / 看 / 聚 / 玩 四个独立的程序化 3D 场景。
 * 所有造型与贴图都在运行时生成，不依赖任何外部图片。
 */

export function createExtraWorlds(ctx) {
    const { THREE, lowPower, makeTexture, addGlow, softGlow, dotTexture } = ctx;
    const clamp01 = (v) => Math.max(0, Math.min(1, v));
    const easeOut = (v) => 1 - Math.pow(1 - clamp01(v), 3);

    const add = (mesh, parent, x = 0, y = 0, z = 0) => {
        mesh.position.set(x, y, z);
        parent.add(mesh);
        return mesh;
    };

    function makeBackdrop({ zenith, horizon, accent, seed }) {
        const uniforms = {
            uTime: { value: 0 },
            uZenith: { value: new THREE.Color(zenith) },
            uHorizon: { value: new THREE.Color(horizon) },
            uAccent: { value: new THREE.Color(accent) },
            uSeed: { value: seed }
        };
        const material = new THREE.ShaderMaterial({
            side: THREE.BackSide,
            depthWrite: false,
            fog: false,
            uniforms,
            vertexShader: /* glsl */ `
                varying vec3 vDir;
                void main() {
                    vDir = normalize(position);
                    gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
                }
            `,
            fragmentShader: /* glsl */ `
                uniform float uTime;
                uniform vec3 uZenith;
                uniform vec3 uHorizon;
                uniform vec3 uAccent;
                uniform float uSeed;
                varying vec3 vDir;

                float hash(vec2 p) {
                    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
                }
                float noise(vec2 p) {
                    vec2 i = floor(p);
                    vec2 f = fract(p);
                    f = f * f * (3.0 - 2.0 * f);
                    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
                               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
                }
                float fbm(vec2 p) {
                    float v = 0.0;
                    float a = 0.5;
                    for (int i = 0; i < 4; i++) {
                        v += a * noise(p);
                        p = p * 2.03 + vec2(7.1, 3.7);
                        a *= 0.5;
                    }
                    return v;
                }

                void main() {
                    vec3 d = normalize(vDir);
                    float h = clamp(d.y, -0.25, 1.0);
                    float detail = smoothstep(-0.02, 0.22, d.y);
                    vec3 col = mix(uHorizon, uZenith, smoothstep(-0.02, 0.72, h));

                    vec2 q = d.xz * 2.2 + vec2(uSeed, -uSeed * 0.63) + d.y * 0.9;
                    float n = fbm(q + vec2(uTime * 0.022, 0.0));
                    float n2 = fbm(q * 2.4 - vec2(uTime * 0.032, uSeed));
                    float band = smoothstep(0.38, 0.82, n) * smoothstep(0.0, 0.46, h);
                    col += uAccent * band * (0.09 + 0.16 * n2) * detail;
                    col += uAccent * exp(-pow((h - 0.04) * 5.4, 2.0)) * 0.11 * detail;

                    gl_FragColor = vec4(col, 1.0);
                    #include <tonemapping_fragment>
                    #include <colorspace_fragment>
                }
            `
        });
        const mesh = new THREE.Mesh(new THREE.SphereGeometry(64, 40, 24), material);
        mesh.frustumCulled = false;
        mesh.renderOrder = -10;
        return { mesh, uniforms };
    }

    function makeDust({ count, rMin, rMax, colors, size, opacity }) {
        const positions = new Float32Array(count * 3);
        const cols = new Float32Array(count * 3);
        const palette = colors.map((c) => new THREE.Color(c));
        for (let i = 0; i < count; i++) {
            const a = Math.random() * Math.PI * 2;
            const y = Math.random() * 2 - 1;
            const r = Math.sqrt(Math.max(0, 1 - y * y));
            const radius = rMin + Math.random() * (rMax - rMin);
            positions[i * 3] = Math.cos(a) * r * radius;
            positions[i * 3 + 1] = y * radius * 0.8;
            positions[i * 3 + 2] = Math.sin(a) * r * radius;
            palette[i % palette.length].toArray(cols, i * 3);
        }
        const geo = new THREE.BufferGeometry();
        geo.setAttribute('position', new THREE.BufferAttribute(positions, 3));
        geo.setAttribute('color', new THREE.BufferAttribute(cols, 3));
        const mat = new THREE.PointsMaterial({
            map: dotTexture,
            size,
            sizeAttenuation: true,
            transparent: true,
            opacity,
            vertexColors: true,
            blending: THREE.AdditiveBlending,
            depthWrite: false,
            fog: false
        });
        return new THREE.Points(geo, mat);
    }

    /* ======================================================================
       02 · 听 —— 唱片行星系
       ====================================================================== */

    function drawOrbDisc(ctx2, S, p) {
        const c = S / 2;
        const R = S * 0.48;
        ctx2.clearRect(0, 0, S, S);
        ctx2.save();
        ctx2.beginPath();
        ctx2.arc(c, c, R, 0, Math.PI * 2);
        ctx2.clip();

        const base = ctx2.createRadialGradient(c - R * 0.28, c - R * 0.3, R * 0.04, c, c, R);
        base.addColorStop(0, p.light);
        base.addColorStop(0.24, p.mid);
        base.addColorStop(0.66, p.deep);
        base.addColorStop(1, p.deep);
        ctx2.fillStyle = base;
        ctx2.fillRect(0, 0, S, S);

        for (let r = S * 0.115; r < R * 0.99; r += S * 0.0062) {
            const alpha = 0.05 + 0.08 * (0.5 + 0.5 * Math.sin(r * 1.9));
            ctx2.strokeStyle = r % 3 === 0 ? `rgba(255,255,255,${alpha * 0.55})` : `rgba(0,0,0,${alpha})`;
            ctx2.lineWidth = 1;
            ctx2.beginPath();
            ctx2.arc(c, c, r, 0, Math.PI * 2);
            ctx2.stroke();
        }

        ctx2.globalCompositeOperation = 'lighter';
        const sheen = ctx2.createLinearGradient(0, 0, S, S);
        sheen.addColorStop(0, 'rgba(255,255,255,0)');
        sheen.addColorStop(0.34, 'rgba(255,255,255,.09)');
        sheen.addColorStop(0.46, 'rgba(255,255,255,.24)');
        sheen.addColorStop(0.55, 'rgba(255,255,255,.04)');
        sheen.addColorStop(0.72, 'rgba(255,220,180,.12)');
        sheen.addColorStop(1, 'rgba(255,255,255,0)');
        ctx2.fillStyle = sheen;
        ctx2.fillRect(0, 0, S, S);
        ctx2.globalCompositeOperation = 'source-over';

        ctx2.strokeStyle = 'rgba(255,255,255,.34)';
        ctx2.lineWidth = 4;
        ctx2.beginPath();
        ctx2.arc(c, c, R - 3, 0, Math.PI * 2);
        ctx2.stroke();

        const lr = R * 0.25;
        const label = ctx2.createRadialGradient(c - lr * 0.25, c - lr * 0.3, lr * 0.05, c, c, lr);
        label.addColorStop(0, p.glow);
        label.addColorStop(0.54, p.light);
        label.addColorStop(1, p.mid);
        ctx2.fillStyle = label;
        ctx2.beginPath();
        ctx2.arc(c, c, lr, 0, Math.PI * 2);
        ctx2.fill();
        ctx2.strokeStyle = 'rgba(10,10,22,.55)';
        ctx2.lineWidth = 5;
        ctx2.beginPath();
        ctx2.arc(c, c, lr, 0, Math.PI * 2);
        ctx2.stroke();

        ctx2.strokeStyle = 'rgba(255,255,255,.55)';
        ctx2.lineWidth = 2;
        for (const rr of [lr * 0.72, lr * 0.48]) {
            ctx2.beginPath();
            ctx2.arc(c, c, rr, 0, Math.PI * 2);
            ctx2.stroke();
        }
        ctx2.fillStyle = 'rgba(8,9,20,.8)';
        ctx2.beginPath();
        ctx2.arc(c, c, lr * 0.16, 0, Math.PI * 2);
        ctx2.fill();
        ctx2.restore();
    }

    function createListenWorld() {
        const group = new THREE.Group();
        group.position.set(0, 1.95, 0);

        const backdrop = makeBackdrop({ zenith: '#05041a', horizon: '#1c143f', accent: '#8668ff', seed: 2.6 });
        group.add(backdrop.mesh);

        const dust = makeDust({ count: lowPower ? 70 : 130, rMin: 4.6, rMax: 11.5, colors: ['#b6a4ff', '#78d8ff', '#ffd39b'], size: 0.1, opacity: 0.62 });
        group.add(dust);

        const coreMaterial = new THREE.MeshStandardMaterial({ color: 0xffe6bc, emissive: 0xffa35a, emissiveIntensity: 2.1, roughness: 0.26, metalness: 0.12, envMapIntensity: 1.25 });
        const core = new THREE.Mesh(new THREE.IcosahedronGeometry(0.56, 3), coreMaterial);
        core.userData.pick = 'listenCore';
        group.add(core);
        const corePickables = [core];
        const coreGlow = addGlow(group, 0xffb86b, 4.4, 0.55, 0, 0, -0.2);
        const coreAura = addGlow(group, 0x8a72ff, 8.4, 0.22, 0, 0, -0.4);
        const coreLight = new THREE.PointLight(0xffbd78, lowPower ? 9 : 15, 13, 2);
        group.add(coreLight);

        const halos = [];
        for (const [radius, rot] of [[0.98, [0.95, 0.18, 0.4]], [1.34, [-0.45, 0.75, 0.2]]]) {
            const halo = new THREE.Mesh(
                new THREE.TorusGeometry(radius, 0.008, 5, 96),
                new THREE.MeshBasicMaterial({ color: 0x9e8cff, transparent: true, opacity: 0.42, blending: THREE.AdditiveBlending, depthWrite: false })
            );
            halo.rotation.set(rot[0], rot[1], rot[2]);
            group.add(halo);
            halos.push(halo);
        }

        const orbitDefs = [
            {
                r: 1.82, tilt: [0.72, 0.1, 0.26], phase: 0.25, speed: 0.31, size: 0.47, dot: 0x8ad9f2,
                palette: { deep: '#071b3c', mid: '#2b5f88', light: '#89d5ee', glow: '#eefcff' }
            },
            {
                r: 2.7, tilt: [-0.44, 0.3, -0.5], phase: 2.15, speed: -0.2, size: 0.6, dot: 0xcaafff,
                palette: { deep: '#190b34', mid: '#5c3c9f', light: '#c2a1ff', glow: '#fff1ff' }
            },
            {
                r: 3.62, tilt: [0.33, -0.25, 0.63], phase: 4.0, speed: 0.14, size: 0.74, dot: 0xffca82,
                palette: { deep: '#2b160d', mid: '#a4662f', light: '#ffd395', glow: '#fff6de' }
            }
        ];

        const planets = [];
        const pickables = corePickables;

        orbitDefs.forEach((def, i) => {
            const tiltGroup = new THREE.Group();
            tiltGroup.rotation.set(def.tilt[0], def.tilt[1], def.tilt[2]);
            group.add(tiltGroup);

            const spinner = new THREE.Group();
            spinner.rotation.y = def.phase;
            tiltGroup.add(spinner);

            const orbit = new THREE.Mesh(
                new THREE.TorusGeometry(def.r, 0.01, 6, 168),
                new THREE.MeshBasicMaterial({ color: def.dot, transparent: true, opacity: 0.33, blending: THREE.AdditiveBlending, depthWrite: false })
            );
            orbit.rotation.x = Math.PI / 2;
            spinner.add(orbit);

            const holder = new THREE.Group();
            holder.position.set(def.r, 0, 0);
            spinner.add(holder);

            const texture = makeTexture(512, 512, (c, w, h) => drawOrbDisc(c, w, def.palette));
            const discMaterial = new THREE.MeshStandardMaterial({
                map: texture,
                emissiveMap: texture,
                emissive: 0xffffff,
                emissiveIntensity: 0.76,
                roughness: 0.34,
                metalness: 0.36,
                envMapIntensity: 1.1,
                side: THREE.DoubleSide
            });
            const disc = new THREE.Mesh(new THREE.CircleGeometry(def.size, 72), discMaterial);
            disc.rotation.x = -Math.PI / 2 + 0.26;
            holder.add(disc);
            disc.userData = { pick: 'listenPlanet', planetIndex: i };
            pickables.push(disc);

            const glow = addGlow(holder, def.dot, def.size * 4.2, 0.32, 0, 0, 0);

            const pulseMaterial = new THREE.MeshBasicMaterial({
                color: def.dot,
                transparent: true,
                opacity: 0,
                blending: THREE.AdditiveBlending,
                depthWrite: false,
                side: THREE.DoubleSide
            });
            const pulse = new THREE.Mesh(new THREE.RingGeometry(0.92, 1, 72), pulseMaterial);
            pulse.rotation.x = -Math.PI / 2 + 0.26;
            pulse.visible = false;
            holder.add(pulse);

            planets.push({
                def, tiltGroup, spinner, holder, disc, glow, pulse, pulseMaterial,
                pulseAge: 99, boost: 0, dir: def.speed < 0 ? -1 : 1
            });
        });

        let active = -1;
        let corePulse = 0.5;
        let time = 0;
        let enterE = 1;
        function enter(p) { enterE = p; }
        function exit() {
            corePulse = Math.max(corePulse, 0.9);
            planets.forEach((p, i) => { p.boost = Math.max(p.boost, 0.55 - i * 0.12); });
        }

        const look = {
            bg: 0x06041a, fog: 0x0b0820, fogDensity: 0.022,
            hemiSky: 0x6b62d8, hemiGround: 0x1b0d24, hemiIntensity: 0.62,
            moonColor: 0xa9b8ff, moonIntensity: 1.25,
            fillColor: 0x8a5cff, fillIntensity: 0.5,
            exposure: 1.12
        };

        function activate(index) {
            active = ((index % planets.length) + planets.length) % planets.length;
            const planet = planets[active];
            planet.boost = 1;
            planet.pulseAge = 0;
            planet.pulse.visible = true;
            corePulse = 1;
        }

        function onClick(hit) {
            if (hit.type === 'listenCore') {
                activate(active + 1);
                return true;
            }
            if (hit.type === 'listenPlanet') {
                activate(hit.object.userData.planetIndex);
                return true;
            }
            return false;
        }

        function update(dt, t) {
            time = t;
            const ent = easeOut(enterE);
            backdrop.uniforms.uTime.value = t;
            dust.rotation.y += dt * 0.026;
            dust.rotation.x = Math.sin(t * 0.08) * 0.05;

            core.rotation.y += dt * 0.22;
            core.rotation.x = Math.sin(t * 0.27) * 0.14;
            corePulse *= Math.exp(-dt * 1.25);
            coreMaterial.emissiveIntensity = 2.0 + corePulse * 1.75 + Math.sin(t * 1.5) * 0.08;
            core.scale.setScalar((1 + corePulse * 0.08 + Math.sin(t * 1.25) * 0.018) * (0.25 + 0.75 * ent));
            coreGlow.material.opacity = (0.46 + corePulse * 0.22) * (0.3 + 0.7 * ent);
            coreGlow.scale.setScalar(4.4 + corePulse * 0.7);
            coreAura.material.opacity = (0.2 + corePulse * 0.11) * (0.3 + 0.7 * ent);
            halos[0].rotation.z += dt * 0.25;
            halos[1].rotation.y -= dt * 0.19;

            for (let i = 0; i < planets.length; i++) {
                const p = planets[i];
                p.boost *= Math.exp(-dt * 1.05);
                p.spinner.rotation.y = p.def.phase + t * p.def.speed * (1 + p.boost * 1.3);
                p.disc.rotation.z += dt * (0.18 + p.boost * 3.6) * p.dir;
                p.holder.position.y = Math.sin(t * 0.72 + p.def.phase) * 0.07;
                p.glow.material.opacity = 0.25 + p.boost * 0.34 + Math.sin(t * 1.9 + p.def.phase) * 0.03;
                p.glow.scale.setScalar(p.def.size * (4.2 + p.boost * 0.8));
                const appear = easeOut(clamp01((ent - i * 0.12) / 0.66));
                p.holder.scale.setScalar(0.16 + 0.84 * appear);
                if (p.pulse.visible) {
                    p.pulseAge += dt;
                    const s = p.def.size * (1.18 + p.pulseAge * 2.5);
                    p.pulse.scale.setScalar(s);
                    p.pulseMaterial.opacity = Math.max(0, 1 - p.pulseAge / 1.3) * 0.68;
                    if (p.pulseAge > 1.3) p.pulse.visible = false;
                }
            }
        }

        return {
            group, pickables, look, update, onClick, enter, exit,
            distWide: 1.03, distNarrow: 1.36, targetWide: 2.0, targetNarrow: 2.15
        };
    }

    /* ======================================================================
       03 · 看 —— 浮光画屏
       ====================================================================== */

    function drawPoster(ctx2, W, H, p, variant) {
        const bg = ctx2.createLinearGradient(0, 0, W * 0.4, H);
        bg.addColorStop(0, p.top);
        bg.addColorStop(0.56, p.mid);
        bg.addColorStop(1, p.bottom);
        ctx2.fillStyle = bg;
        ctx2.fillRect(0, 0, W, H);

        const halo = ctx2.createRadialGradient(W * p.sx, H * p.sy, 0, W * p.sx, H * p.sy, W * 0.78);
        halo.addColorStop(0, p.halo);
        halo.addColorStop(1, 'rgba(0,0,0,0)');
        ctx2.fillStyle = halo;
        ctx2.fillRect(0, 0, W, H);

        const sun = () => {
            const r = W * 0.255;
            const g = ctx2.createRadialGradient(W * p.sx - r * 0.25, H * p.sy - r * 0.28, r * 0.05, W * p.sx, H * p.sy, r);
            g.addColorStop(0, p.sunTop);
            g.addColorStop(1, p.sunBottom);
            ctx2.fillStyle = g;
            ctx2.beginPath();
            ctx2.arc(W * p.sx, H * p.sy, r, 0, Math.PI * 2);
            ctx2.fill();
        };

        if (variant === 0) {
            sun();
            ctx2.fillStyle = 'rgba(18,12,24,.56)';
            ctx2.beginPath();
            ctx2.ellipse(W * 0.36, H * 0.46, W * 0.34, H * 0.024, -0.08, 0, Math.PI * 2);
            ctx2.fill();
            ctx2.fillStyle = p.ridge1;
            ctx2.beginPath();
            ctx2.moveTo(0, H * 0.77);
            ctx2.bezierCurveTo(W * 0.2, H * 0.64, W * 0.34, H * 0.72, W * 0.5, H * 0.7);
            ctx2.bezierCurveTo(W * 0.68, H * 0.68, W * 0.82, H * 0.75, W, H * 0.66);
            ctx2.lineTo(W, H);
            ctx2.lineTo(0, H);
            ctx2.fill();
            ctx2.fillStyle = p.ridge2;
            ctx2.beginPath();
            ctx2.moveTo(0, H * 0.87);
            ctx2.bezierCurveTo(W * 0.24, H * 0.8, W * 0.44, H * 0.87, W * 0.64, H * 0.82);
            ctx2.bezierCurveTo(W * 0.82, H * 0.78, W * 0.92, H * 0.85, W, H * 0.8);
            ctx2.lineTo(W, H);
            ctx2.lineTo(0, H);
            ctx2.fill();
            ctx2.strokeStyle = p.accent;
            ctx2.globalAlpha = 0.5;
            for (let i = 0; i < 7; i++) {
                const y = H * (0.865 + i * 0.014);
                const w = W * (0.22 - i * 0.02);
                ctx2.lineWidth = 2;
                ctx2.beginPath();
                ctx2.moveTo(W * 0.5 - w, y);
                ctx2.lineTo(W * 0.5 + w, y);
                ctx2.stroke();
            }
            ctx2.globalAlpha = 1;
        } else if (variant === 1) {
            ctx2.fillStyle = p.sunTop;
            ctx2.beginPath();
            ctx2.arc(W * 0.68, H * 0.25, W * 0.085, 0, Math.PI * 2);
            ctx2.fill();
            for (let layer = 0; layer < 7; layer++) {
                const base = H * (0.5 + layer * 0.068);
                const amp = H * (0.03 + layer * 0.007);
                const grad = ctx2.createLinearGradient(W * 0.5, base - amp, W * 0.5, base + amp * 3);
                grad.addColorStop(0, p.waves[layer % p.waves.length]);
                grad.addColorStop(1, p.bottom);
                ctx2.fillStyle = grad;
                ctx2.beginPath();
                ctx2.moveTo(0, H);
                ctx2.lineTo(0, base);
                for (let x = 0; x <= W; x += 8) {
                    const y = base + Math.sin((x / W) * Math.PI * (2.2 + layer * 0.35) + layer * 0.9) * amp;
                    ctx2.lineTo(x, y);
                }
                ctx2.lineTo(W, H);
                ctx2.fill();
            }
            ctx2.strokeStyle = 'rgba(255,255,255,.35)';
            ctx2.lineWidth = 2;
            for (let i = 0; i < 4; i++) {
                ctx2.beginPath();
                ctx2.moveTo(W * (0.2 + i * 0.16), H * (0.56 + i * 0.04));
                ctx2.lineTo(W * (0.3 + i * 0.16), H * (0.56 + i * 0.04));
                ctx2.stroke();
            }
        } else if (variant === 2) {
            ctx2.fillStyle = p.sunTop;
            ctx2.beginPath();
            ctx2.arc(W * 0.62, H * 0.3, W * 0.18, 0, Math.PI * 2);
            ctx2.fill();
            const layers = [
                [0.56, p.ridges[0]], [0.64, p.ridges[1]], [0.72, p.ridges[2]], [0.82, p.ridges[3]]
            ];
            layers.forEach(([base, color], i) => {
                ctx2.fillStyle = color;
                ctx2.beginPath();
                ctx2.moveTo(0, H);
                ctx2.lineTo(0, H * (base + 0.08));
                ctx2.bezierCurveTo(W * 0.2, H * (base - 0.08 - i * 0.02), W * 0.36, H * (base + 0.04), W * 0.52, H * (base - 0.02));
                ctx2.bezierCurveTo(W * 0.7, H * (base - 0.1), W * 0.84, H * (base + 0.07), W, H * (base - 0.03));
                ctx2.lineTo(W, H);
                ctx2.fill();
                const mist = ctx2.createLinearGradient(0, H * (base - 0.02), 0, H * (base + 0.045));
                mist.addColorStop(0, 'rgba(255,236,246,0)');
                mist.addColorStop(0.5, 'rgba(255,236,246,.16)');
                mist.addColorStop(1, 'rgba(255,236,246,0)');
                ctx2.fillStyle = mist;
                ctx2.fillRect(0, H * (base - 0.02), W, H * 0.07);
            });
        } else if (variant === 3) {
            ctx2.fillStyle = p.ridge1;
            ctx2.beginPath();
            ctx2.moveTo(0, H * 0.71);
            ctx2.bezierCurveTo(W * 0.25, H * 0.66, W * 0.5, H * 0.74, W * 0.74, H * 0.68);
            ctx2.bezierCurveTo(W * 0.88, H * 0.65, W * 0.96, H * 0.68, W, H * 0.67);
            ctx2.lineTo(W, H);
            ctx2.lineTo(0, H);
            ctx2.fill();
            for (let i = 0; i < 18; i++) {
                const x = W * (0.12 + ((i * 37) % 76) / 100);
                const y = H * (0.26 + ((i * 53) % 40) / 100);
                const r = W * (0.016 + ((i * 13) % 9) / 1000);
                const g = ctx2.createRadialGradient(x, y, 0, x, y, r * 5);
                g.addColorStop(0, 'rgba(255,246,214,.98)');
                g.addColorStop(0.35, 'rgba(255,193,110,.55)');
                g.addColorStop(1, 'rgba(255,150,70,0)');
                ctx2.fillStyle = g;
                ctx2.beginPath();
                ctx2.arc(x, y, r * 5, 0, Math.PI * 2);
                ctx2.fill();
                ctx2.fillStyle = 'rgba(255,216,150,.15)';
                ctx2.fillRect(x - r * 0.4, y + r * 2.3, r * 0.8, H * 0.08);
            }
        } else {
            ctx2.save();
            ctx2.translate(W * 0.82, H * 0.18);
            ctx2.rotate(-0.62);
            const beam = ctx2.createLinearGradient(0, -W * 0.18, 0, W * 0.18);
            beam.addColorStop(0, 'rgba(150,200,255,0)');
            beam.addColorStop(0.5, p.accent);
            beam.addColorStop(1, 'rgba(150,200,255,0)');
            ctx2.fillStyle = beam;
            ctx2.globalAlpha = 0.34;
            ctx2.fillRect(-W * 1.6, -W * 0.14, W * 3.2, W * 0.28);
            ctx2.restore();
            for (let i = 0; i < 5; i++) {
                ctx2.strokeStyle = i % 2 ? 'rgba(170,200,255,.34)' : 'rgba(255,214,154,.35)';
                ctx2.lineWidth = 2;
                ctx2.beginPath();
                ctx2.arc(W * 0.24, H * 0.92, W * (0.28 + i * 0.17), -Math.PI * 0.62, -Math.PI * 0.2);
                ctx2.stroke();
            }
            const pts = [[0.3, 0.3], [0.52, 0.22], [0.66, 0.39], [0.44, 0.5], [0.62, 0.58]];
            ctx2.strokeStyle = 'rgba(230,235,255,.42)';
            ctx2.lineWidth = 1.6;
            ctx2.beginPath();
            pts.forEach(([px, py], i) => {
                if (i === 0) ctx2.moveTo(px * W, py * H);
                else ctx2.lineTo(px * W, py * H);
            });
            ctx2.stroke();
            pts.forEach(([px, py], i) => {
                ctx2.fillStyle = i === 2 ? '#ffe3b0' : '#d8e4ff';
                ctx2.beginPath();
                ctx2.arc(px * W, py * H, i === 2 ? 5 : 3, 0, Math.PI * 2);
                ctx2.fill();
            });
            ctx2.fillStyle = p.sunTop;
            ctx2.beginPath();
            ctx2.arc(W * 0.68, H * 0.25, W * 0.06, 0, Math.PI * 2);
            ctx2.fill();
        }

        // grain
        for (let i = 0; i < 470; i++) {
            ctx2.fillStyle = i % 2 ? 'rgba(255,255,255,.035)' : 'rgba(0,0,0,.055)';
            ctx2.fillRect(Math.random() * W, Math.random() * H, 1 + Math.random() * 3, 1 + Math.random() * 2);
        }

        // print frame + quiet caption bars
        ctx2.strokeStyle = 'rgba(255,242,220,.26)';
        ctx2.lineWidth = 2;
        ctx2.strokeRect(18, 18, W - 36, H - 36);
        ctx2.fillStyle = 'rgba(255,242,220,.45)';
        ctx2.fillRect(38, H - 47, 36, 2);
        ctx2.fillStyle = 'rgba(255,242,220,.24)';
        ctx2.fillRect(82, H - 47, 16, 2);
        ctx2.fillRect(38, H - 39, 60, 2);
    }

    const POSTER_PALETTES = [
        { top: '#140d1c', mid: '#2e1526', bottom: '#120a12', sx: 0.5, sy: 0.35, halo: 'rgba(255,166,104,.42)', sunTop: '#fff0c8', sunBottom: '#ff9b62', ridge1: '#1c1324', ridge2: '#090810', accent: '#ffd397', quote: 'moon' },
        { top: '#041b26', mid: '#0a3140', bottom: '#031018', sx: 0.62, sy: 0.3, halo: 'rgba(88,214,232,.34)', sunTop: '#d5fcff', sunBottom: '#55c9dc', waves: ['rgba(94,196,216,.48)', 'rgba(54,142,172,.55)', 'rgba(30,94,130,.62)', 'rgba(16,60,94,.72)'], accent: '#a8ecf5' },
        { top: '#160f31', mid: '#3b225c', bottom: '#100b24', sx: 0.62, sy: 0.3, halo: 'rgba(255,172,198,.32)', sunTop: '#ffe6de', sunBottom: '#ffa0b6', ridges: ['#3b2b68', '#2a1e52', '#1a143c', '#0c0a20'], accent: '#ffd3dd' },
        { top: '#24110b', mid: '#4d2216', bottom: '#140906', sx: 0.5, sy: 0.4, halo: 'rgba(255,168,88,.36)', sunTop: '#fff0c2', sunBottom: '#ffac5c', ridge1: '#2a130d', accent: '#ffd18a' },
        { top: '#081123', mid: '#17284d', bottom: '#070b18', sx: 0.68, sy: 0.25, halo: 'rgba(130,170,255,.3)', sunTop: '#eaf2ff', sunBottom: '#a6c4ff', accent: 'rgba(150,188,255,.85)' }
    ];

    function createWatchWorld() {
        const group = new THREE.Group();
        group.position.set(0, 1.95, 0);

        const backdrop = makeBackdrop({ zenith: '#040d1a', horizon: '#11303c', accent: '#38c7db', seed: 5.2 });
        group.add(backdrop.mesh);

        const dust = makeDust({ count: lowPower ? 55 : 90, rMin: 4.2, rMax: 12, colors: ['#9be8f2', '#f4ddb5', '#c6b3ff'], size: 0.09, opacity: 0.55 });
        group.add(dust);

        const portalGlow = addGlow(group, 0x6fd8e6, 9.5, 0.2, 0, 0.35, -2.5);
        const portalRing = new THREE.Group();
        portalRing.position.set(0, 0.35, -2.35);
        portalRing.add(new THREE.Mesh(
            new THREE.TorusGeometry(2.78, 0.022, 8, 180),
            new THREE.MeshBasicMaterial({ color: 0x9de4ee, transparent: true, opacity: 0.34, blending: THREE.AdditiveBlending, depthWrite: false })
        ));
        group.add(portalRing);
        const portalRing2 = new THREE.Group();
        portalRing2.position.set(0, 0.35, -2.4);
        portalRing2.add(new THREE.Mesh(
            new THREE.TorusGeometry(2.96, 0.007, 6, 180),
            new THREE.MeshBasicMaterial({ color: 0xf0d6a6, transparent: true, opacity: 0.26, blending: THREE.AdditiveBlending, depthWrite: false })
        ));
        group.add(portalRing2);

        const poolTexture = makeTexture(256, 256, (ctx2, w, h) => {
            const g = ctx2.createRadialGradient(w / 2, h / 2, 0, w / 2, h / 2, w / 2);
            g.addColorStop(0, 'rgba(130,225,240,.55)');
            g.addColorStop(0.36, 'rgba(80,170,195,.2)');
            g.addColorStop(1, 'rgba(40,120,150,0)');
            ctx2.fillStyle = g;
            ctx2.fillRect(0, 0, w, h);
        });
        const poolMaterial = new THREE.MeshBasicMaterial({ map: poolTexture, transparent: true, opacity: 0.55, blending: THREE.AdditiveBlending, depthWrite: false, toneMapped: false });
        const pool = new THREE.Mesh(new THREE.PlaneGeometry(9.6, 5.8), poolMaterial);
        pool.rotation.x = -Math.PI / 2;
        pool.position.set(0, -1.4, -0.25);
        group.add(pool);

        const defs = [
            { x: -3.12, y: 0.06, z: -1.05, w: 1.4, h: 2.25, ry: 0.34, variant: 4, accent: 0x9ec4ff, phase: 0.3 },
            { x: -1.6, y: 0.48, z: -0.28, w: 1.62, h: 2.62, ry: 0.16, variant: 2, accent: 0xffa9c2, phase: 1.7 },
            { x: 0, y: 0.34, z: 0.42, w: 1.9, h: 3.0, ry: 0, variant: 0, accent: 0xffc37e, phase: 3.1 },
            { x: 1.6, y: 0.52, z: -0.28, w: 1.62, h: 2.62, ry: -0.16, variant: 3, accent: 0xffb46e, phase: 4.4 },
            { x: 3.12, y: 0.08, z: -1.05, w: 1.4, h: 2.25, ry: -0.34, variant: 1, accent: 0x8fdce8, phase: 5.5 }
        ];

        const panels = [];
        const pickables = [];
        let focus = 2;
        let enterE = 1;
        let exitBoost = 0;
        function enter(p) { enterE = p; }
        function exit() { exitBoost = 1; }

        defs.forEach((def, i) => {
            const palette = POSTER_PALETTES[def.variant];
            const texture = makeTexture(512, 720, (c, w, h) => drawPoster(c, w, h, palette, def.variant));
            const holder = new THREE.Group();
            holder.position.set(def.x, def.y, def.z);
            holder.rotation.y = def.ry;
            group.add(holder);

            const back = add(new THREE.Mesh(new THREE.PlaneGeometry(def.w + 0.1, def.h + 0.1), new THREE.MeshBasicMaterial({ color: 0x03080d })), holder, 0, 0, -0.018);
            const panelMaterial = new THREE.MeshBasicMaterial({ map: texture, toneMapped: false });
            const panel = add(new THREE.Mesh(new THREE.PlaneGeometry(def.w, def.h), panelMaterial), holder, 0, 0, 0);
            const frameMaterial = new THREE.LineBasicMaterial({ color: 0xf4dfb9, transparent: true, opacity: 0.48 });
            const frame = new THREE.LineSegments(new THREE.EdgesGeometry(new THREE.PlaneGeometry(def.w + 0.045, def.h + 0.045)), frameMaterial);
            frame.position.z = 0.012;
            holder.add(frame);

            const haloMaterial = new THREE.SpriteMaterial({ map: softGlow, color: def.accent, transparent: true, opacity: 0.08, blending: THREE.AdditiveBlending, depthWrite: false, fog: false });
            const halo = new THREE.Sprite(haloMaterial);
            halo.scale.set(def.w * 2.4, def.h * 1.7, 1);
            halo.position.z = -0.16;
            holder.add(halo);

            panel.userData = { pick: 'watchPanel', panelIndex: i };
            pickables.push(panel);

            panels.push({ def, holder, panel, panelMaterial, frameMaterial, haloMaterial, halo, back, glow: 0.3 + (i === focus ? 1 : 0) });
        });

        const look = {
            bg: 0x04121c, fog: 0x071b26, fogDensity: 0.02,
            hemiSky: 0x5db7d6, hemiGround: 0x160d12, hemiIntensity: 0.58,
            moonColor: 0x9be6f2, moonIntensity: 1.1,
            fillColor: 0xffb37a, fillIntensity: 0.35,
            exposure: 1.1
        };

        function setFocus(index) {
            focus = ((index % panels.length) + panels.length) % panels.length;
            const accent = new THREE.Color(panels[focus].def.accent);
            portalRing.children[0].material.color.copy(accent);
            portalRing2.children[0].material.color.copy(accent);
            portalGlow.material.color.copy(accent);
            poolMaterial.color.copy(accent).lerp(new THREE.Color(0xffffff), 0.35);
        }
        poolMaterial.color.setHex(0x9de4ee);

        function onClick(hit) {
            if (hit.type === 'watchPanel') {
                setFocus(hit.object.userData.panelIndex);
                return true;
            }
            return false;
        }

        function update(dt, t) {
            backdrop.uniforms.uTime.value = t;
            const ent = easeOut(enterE);
            exitBoost *= Math.exp(-dt * 1.15);
            dust.rotation.y += dt * (0.008 + exitBoost * 0.05);
            portalRing.rotation.z += dt * (0.028 + exitBoost * 0.3);
            portalRing2.rotation.z -= dt * (0.036 + exitBoost * 0.4);
            portalRing.scale.setScalar(0.35 + 0.65 * ent);
            portalRing2.scale.setScalar(0.35 + 0.65 * ent);
            const damp = 1 - Math.exp(-dt * 4.6);

            panels.forEach((p, i) => {
                p.glow += ((i === focus ? 1 : 0) - p.glow) * damp;
                const f = p.glow;
                p.holder.position.z = p.def.z + f * 0.92;
                p.holder.position.y = p.def.y + Math.sin(t * 0.55 + p.def.phase) * 0.055;
                p.holder.rotation.y = p.def.ry * (1 - f * 0.55);
                p.holder.rotation.z = Math.sin(t * 0.42 + p.def.phase) * 0.011;
                const appear = easeOut(clamp01((ent - Math.abs(i - 2) * 0.1) / 0.6));
                const scale = (0.925 + f * 0.16 + (1 - f) * (i === 2 ? 0.03 : 0)) * (0.24 + 0.76 * appear);
                p.holder.scale.setScalar(scale);
                const shade = (0.68 + f * 0.32) * (0.45 + 0.55 * ent);
                p.panelMaterial.color.setRGB(shade, shade, shade);
                p.frameMaterial.opacity = (0.28 + f * 0.5) * (0.3 + 0.7 * ent);
                p.haloMaterial.opacity = 0.06 + f * 0.26 + Math.sin(t * 1.3 + p.def.phase) * 0.012;
                p.halo.scale.set(p.def.w * (2.3 + f * 0.4), p.def.h * (1.6 + f * 0.3), 1);
                p.panel.rotation.x = Math.sin(t * 0.33 + p.def.phase) * 0.012;
            });
            portalGlow.material.opacity = (0.17 + panels[focus].glow * 0.10 + Math.sin(t * 1.1) * 0.015) * (0.3 + 0.7 * ent);
            poolMaterial.opacity = (0.48 + panels[focus].glow * 0.12) * (0.3 + 0.7 * ent);
        }

        portalGlow.material.color.copy(new THREE.Color(defs[focus].accent));

        return {
            group, pickables, look, update, onClick, enter, exit,
            distWide: 0.96, distNarrow: 1.24, targetWide: 1.95, targetNarrow: 2.05
        };
    }

    /* ======================================================================
       04 · 聚 —— 围炉灯网
       ====================================================================== */

    function createGatherWorld() {
        const group = new THREE.Group();
        group.position.set(0, 1.95, 0);

        const backdrop = makeBackdrop({ zenith: '#120817', horizon: '#361726', accent: '#ff866e', seed: 8.4 });
        group.add(backdrop.mesh);

        const dust = makeDust({ count: lowPower ? 60 : 100, rMin: 3.8, rMax: 11, colors: ['#ffb07a', '#ff8c9e', '#ffd9a6'], size: 0.1, opacity: 0.6 });
        group.add(dust);

        // low round table + glowing tea bowl
        const tableMat = new THREE.MeshStandardMaterial({ color: 0x2a1710, roughness: 0.5, metalness: 0.12, envMapIntensity: 0.8 });
        const pedestal = add(new THREE.Mesh(new THREE.CylinderGeometry(1.18, 1.34, 0.16, 48), tableMat), group, 0, -1.1, 0);
        pedestal.receiveShadow = false;
        const rim = add(new THREE.Mesh(new THREE.TorusGeometry(1.18, 0.022, 8, 100), new THREE.MeshStandardMaterial({ color: 0xdca765, roughness: 0.3, metalness: 0.7, envMapIntensity: 1.1, emissive: 0x3b2108, emissiveIntensity: 0.35 })), group, 0, -1.02, 0);
        rim.rotation.x = Math.PI / 2;
        const innerRing = add(new THREE.Mesh(new THREE.TorusGeometry(0.74, 0.012, 6, 80), new THREE.MeshBasicMaterial({ color: 0xffc68a, transparent: true, opacity: 0.32, blending: THREE.AdditiveBlending, depthWrite: false })), group, 0, -0.995, 0);
        innerRing.rotation.x = Math.PI / 2;

        const bowlMat = new THREE.MeshStandardMaterial({ color: 0x40312d, roughness: 0.32, metalness: 0.28, envMapIntensity: 1.1, side: THREE.DoubleSide });
        const bowl = add(new THREE.Mesh(new THREE.CylinderGeometry(0.5, 0.27, 0.24, 40, 1, true), bowlMat), group, 0, -0.88, 0);
        bowl.userData.pick = 'gatherCore';
        const bowlRim = add(new THREE.Mesh(new THREE.TorusGeometry(0.5, 0.025, 10, 72), bowlMat), group, 0, -0.76, 0);
        bowlRim.rotation.x = Math.PI / 2;
        const teaMat = new THREE.MeshBasicMaterial({ color: 0xffbe70, toneMapped: true });
        const teaSurface = add(new THREE.Mesh(new THREE.CircleGeometry(0.465, 48), teaMat), group, 0, -0.772, 0);
        teaSurface.rotation.x = -Math.PI / 2;
        teaSurface.userData.pick = 'gatherCore';
        const bowlGlow = addGlow(group, 0xffa45f, 3.8, 0.42, 0, -0.66, -0.05);
        const bowlLight = new THREE.PointLight(0xffa45c, lowPower ? 10 : 16, 9, 2);
        bowlLight.position.set(0, -0.55, 0.2);
        group.add(bowlLight);

        const steamSprites = [];
        for (let i = 0; i < 3; i++) {
            const sm = new THREE.SpriteMaterial({ map: dotTexture, color: 0xffe2c4, transparent: true, opacity: 0.12, depthWrite: false });
            const sprite = new THREE.Sprite(sm);
            sprite.userData = { phase: i * 1.4, baseX: (i - 1) * 0.12 };
            group.add(sprite);
            steamSprites.push(sprite);
        }

        // floating memory cards: live photos & illustrations around the tea table
        function drawMemoryCard(ctx, W, H, seed, palette) {
            const rnd = (k) => {
                const x = Math.sin(seed * 127.1 + k * 311.7) * 43758.5453;
                return x - Math.floor(x);
            };
            const bg = ctx.createLinearGradient(0, 0, W * 0.35, H);
            bg.addColorStop(0, palette.top);
            bg.addColorStop(0.55, palette.mid);
            bg.addColorStop(1, palette.bottom);
            ctx.fillStyle = bg;
            ctx.fillRect(0, 0, W, H);

            // stage light beams
            ctx.save();
            ctx.globalCompositeOperation = 'lighter';
            for (let i = 0; i < 4; i++) {
                const x = W * (0.15 + rnd(i) * 0.7);
                const beam = ctx.createLinearGradient(x, 0, x + (rnd(i + 5) - 0.5) * W * 0.5, H * 0.85);
                beam.addColorStop(0, palette.beams[i % palette.beams.length] + '00');
                beam.addColorStop(0.25, palette.beams[i % palette.beams.length] + '66');
                beam.addColorStop(1, palette.beams[i % palette.beams.length] + '00');
                ctx.fillStyle = beam;
                ctx.beginPath();
                ctx.moveTo(x, 0);
                ctx.lineTo(x + W * 0.05, 0);
                ctx.lineTo(x + W * (rnd(i + 9) - 0.5) * 0.7 + W * 0.12, H);
                ctx.lineTo(x + W * (rnd(i + 13) - 0.5) * 0.7 - W * 0.06, H);
                ctx.closePath();
                ctx.fill();
            }
            // bokeh / stage lights
            for (let i = 0; i < 26; i++) {
                const r = W * (0.012 + rnd(i + 21) * 0.055);
                const cx = W * (0.08 + rnd(i + 33) * 0.84);
                const cy = H * (0.08 + rnd(i + 41) * 0.62);
                const glow = ctx.createRadialGradient(cx, cy, 0, cx, cy, r * 3.2);
                const color = palette.lights[i % palette.lights.length];
                glow.addColorStop(0, color + 'cc');
                glow.addColorStop(0.4, color + '55');
                glow.addColorStop(1, color + '00');
                ctx.fillStyle = glow;
                ctx.fillRect(cx - r * 3.2, cy - r * 3.2, r * 6.4, r * 6.4);
            }
            ctx.restore();

            // crowd silhouette at the bottom
            ctx.fillStyle = palette.crowd;
            ctx.beginPath();
            ctx.moveTo(0, H);
            ctx.lineTo(0, H * 0.82);
            for (let i = 0; i <= 12; i++) {
                const x = (i / 12) * W;
                const h = H * (0.08 + rnd(i + 61) * 0.1);
                ctx.quadraticCurveTo(x - W * 0.045, H * 0.84 - h, x, H * 0.86 - h * 0.35);
                ctx.quadraticCurveTo(x + W * 0.045, H * 0.84 - h * 0.7, x + W * 0.03, H * 0.89);
            }
            ctx.lineTo(W, H);
            ctx.closePath();
            ctx.fill();

            // subtle film grain & vignette
            const vignette = ctx.createRadialGradient(W / 2, H * 0.44, W * 0.12, W / 2, H * 0.5, H * 0.72);
            vignette.addColorStop(0, 'rgba(0,0,0,0)');
            vignette.addColorStop(1, 'rgba(2,2,8,.62)');
            ctx.fillStyle = vignette;
            ctx.fillRect(0, 0, W, H);
            for (let i = 0; i < 160; i++) {
                ctx.fillStyle = rnd(i + 91) > 0.5 ? 'rgba(255,255,255,.035)' : 'rgba(0,0,0,.09)';
                ctx.fillRect(rnd(i + 111) * W, rnd(i + 131) * H, 1.6, 1.6);
            }
        }

        const memoryPalettes = [
            { top: '#2c1334', mid: '#571f44', bottom: '#090711', beams: ['#ffb26b', '#ff8ba7'], lights: ['#ffd49a', '#ff9db5', '#ffe8c4'], crowd: '#0b0710' },
            { top: '#0d2138', mid: '#1d4b66', bottom: '#060a12', beams: ['#8fdcff', '#b9b0ff'], lights: ['#b7ebff', '#ffe2a8', '#c9bcff'], crowd: '#070b12' },
            { top: '#2c1a0f', mid: '#6b3820', bottom: '#0a0707', beams: ['#ffc57a', '#ffe6b8'], lights: ['#ffdca4', '#ffb378', '#fff2d8'], crowd: '#0d0808' },
            { top: '#1a1236', mid: '#3a2466', bottom: '#080712', beams: ['#c8a6ff', '#ffb6d6'], lights: ['#e2c8ff', '#ffc0d8', '#ffe6b0'], crowd: '#090711' },
            { top: '#0f2a27', mid: '#215047', bottom: '#060b0b', beams: ['#9df1d6', '#ffe1a4'], lights: ['#bdffe8', '#ffe7b3', '#a8d8ff'], crowd: '#060b0a' }
        ];
        const memoryOrbit = new THREE.Group();
        group.add(memoryOrbit);
        const memories = [];
        const memoryCount = memoryPalettes.length;
        memoryPalettes.forEach((palette, i) => {
            const angle = (i / memoryCount) * Math.PI * 2 + 0.5;
            const radius = 2.75 + (i % 2) * 0.32;
            const height = -0.05 + Math.sin(i * 1.7) * 0.4;
            const holder = new THREE.Group();
            holder.position.set(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
            holder.rotation.y = Math.PI / 2 - angle;
            memoryOrbit.add(holder);

            const w = 0.66;
            const h = 0.86;
            const texture = makeTexture(320, 416, (c, cw, ch) => drawMemoryCard(c, cw, ch, i * 3.7 + 1.3, palette));
            const cardMat = new THREE.MeshBasicMaterial({ map: texture, transparent: true, toneMapped: false, side: THREE.DoubleSide });
            const card = new THREE.Mesh(new THREE.PlaneGeometry(w, h), cardMat);
            holder.add(card);
            const frame = new THREE.LineSegments(
                new THREE.EdgesGeometry(new THREE.PlaneGeometry(w + 0.06, h + 0.06)),
                new THREE.LineBasicMaterial({ color: 0xf2d4a2, transparent: true, opacity: 0.5 })
            );
            frame.position.z = 0.008;
            holder.add(frame);
            const glow = addGlow(holder, parseInt(palette.lights[0].slice(1), 16), 1.35, 0.16, 0, 0, -0.06);
            memories.push({ holder, cardMat, frameMat: frame.material, glow, baseY: height, phase: i * 1.3, angle });
        });

        let memoryPulse = 0.4;

        const NODE_COUNT = 9;
        const nodeColors = [0xffa27d, 0xffd18c, 0xff8fa9, 0x8fdce6, 0xffb37a, 0xffdca4, 0xff9c8a, 0x9fe3cf, 0xffc27a];
        const nodes = [];
        const pickables = [bowl, teaSurface];

        const layout = [
            [0.35, 2.15, 0.1], [1.05, 2.55, 0.86], [1.65, 2.3, 1.38], [2.25, 2.9, 0.35],
            [2.85, 2.65, 1.0], [3.25, 2.35, 0.52], [3.55, 2.25, 0.15], [4.05, 2.5, 0.95], [4.65, 2.32, 1.25]
        ];

        layout.forEach(([angle, radius, height], i) => {
            const color = nodeColors[i % nodeColors.length];
            const lantern = new THREE.Group();
            const base = new THREE.Vector3(Math.cos(angle) * radius, height - 2.35, Math.sin(angle) * radius);
            lantern.position.copy(base);
            group.add(lantern);

            const capMat = new THREE.MeshStandardMaterial({ color: 0x2a1a12, roughness: 0.5, metalness: 0.35, envMapIntensity: 0.7 });
            const lanternMat = new THREE.MeshStandardMaterial({ color, emissive: color, emissiveIntensity: 1.45, roughness: 0.58, metalness: 0.05 });
            const body = add(new THREE.Mesh(new THREE.SphereGeometry(0.175, 20, 14), lanternMat), lantern);
            body.scale.y = 1.16;
            body.userData = { pick: 'gatherNode', nodeIndex: i };
            pickables.push(body);
            const capTop = add(new THREE.Mesh(new THREE.CylinderGeometry(0.075, 0.1, 0.045, 14), capMat), lantern, 0, 0.215, 0);
            const capBottom = add(new THREE.Mesh(new THREE.CylinderGeometry(0.09, 0.07, 0.04, 14), capMat), lantern, 0, -0.215, 0);
            const tassel = add(new THREE.Mesh(new THREE.ConeGeometry(0.028, 0.2, 8), new THREE.MeshStandardMaterial({ color: 0xd4674d, roughness: 0.7 })), lantern, 0, -0.34, 0);
            tassel.rotation.x = Math.PI;
            const glow = addGlow(lantern, color, 1.2, 0.32, 0, 0, -0.02);

            nodes.push({ group: lantern, base, body, lanternMat, glow, color, phase: i * 0.83, energy: 0, kickAt: -1, neighbors: [(i + 1) % NODE_COUNT, (i + NODE_COUNT - 1) % NODE_COUNT] });
        });

        // light threads: lantern ring + threads to the tea bowl
        const edges = [];
        const centerPoint = new THREE.Vector3(0, 0.2, 0);
        const threadColor = new THREE.Color(0xffc48a);

        function addThread(aIndex, bIndex, centerEdge) {
            const a = centerEdge ? centerPoint : nodes[aIndex].base;
            const b = centerEdge ? nodes[bIndex].base : nodes[bIndex].base;
            const mid = a.clone().add(b).multiplyScalar(0.5);
            mid.y += centerEdge ? 0.18 : 0.26;
            mid.multiplyScalar(0.98);
            const curve = new THREE.QuadraticBezierCurve3(a.clone(), mid, b.clone());
            const material = new THREE.MeshBasicMaterial({ color: threadColor, transparent: true, opacity: centerEdge ? 0.09 : 0.13, blending: THREE.AdditiveBlending, depthWrite: false });
            const mesh = new THREE.Mesh(new THREE.TubeGeometry(curve, 28, centerEdge ? 0.008 : 0.011, 5, false), material);
            group.add(mesh);
            edges.push({ a: centerEdge ? -1 : aIndex, b: bIndex, material, base: centerEdge ? 0.08 : 0.12, gain: centerEdge ? 0.32 : 0.45 });
        }
        for (let i = 0; i < NODE_COUNT; i++) {
            addThread(i, (i + 1) % NODE_COUNT, false);
            addThread(0, i, true);
        }

        let coreEnergy = 0.4;
        let time = 0;
        let enterE = 1;
        function enter(p) { enterE = p; }
        function exit() {
            nodes.forEach((n, i) => { n.kickAt = time + i * 0.028; });
            coreEnergy = Math.max(coreEnergy, 0.75);
            memoryPulse = 1;
        }
        const look = {
            bg: 0x120813, fog: 0x1a0b15, fogDensity: 0.022,
            hemiSky: 0xd17f88, hemiGround: 0x24100f, hemiIntensity: 0.62,
            moonColor: 0xffc39b, moonIntensity: 1.45,
            fillColor: 0x8a54c8, fillIntensity: 0.4,
            exposure: 1.13
        };

        function ignite(index, delay = 0) {
            const node = nodes[index];
            node.kickAt = Math.min(node.kickAt < 0 ? Infinity : node.kickAt, time + delay);
        }

        function onClick(hit) {
            if (hit.type === 'gatherNode') {
                const index = hit.object.userData.nodeIndex;
                ignite(index, 0);
                nodes[index].neighbors.forEach((n, k) => ignite(n, 0.2 + k * 0.06));
                nodes[(index + 2) % NODE_COUNT].kickAt = time + 0.36;
                nodes[(index + NODE_COUNT - 2) % NODE_COUNT].kickAt = time + 0.36;
                coreEnergy = Math.max(coreEnergy, 0.8);
                memoryPulse = Math.max(memoryPulse, 0.9);
                return true;
            }
            if (hit.type === 'gatherCore') {
                nodes.forEach((n, i) => ignite(i, (i % 3) * 0.1 + Math.floor(i / 3) * 0.08));
                coreEnergy = 1;
                memoryPulse = 1;
                return true;
            }
            return false;
        }

        function update(dt, t) {
            time = t;
            const ent = easeOut(enterE);
            backdrop.uniforms.uTime.value = t;
            dust.rotation.y -= dt * 0.01;
            coreEnergy *= Math.exp(-dt * 1.15);
            memoryPulse *= Math.exp(-dt * 1.25);
            memoryOrbit.rotation.y += dt * 0.055;

            nodes.forEach((n, i) => {
                if (n.kickAt >= 0 && t >= n.kickAt) {
                    n.energy = 1;
                    n.kickAt = -1;
                }
                n.energy *= Math.exp(-dt * 1.35);
                const e = n.energy;
                const st = easeOut(clamp01((ent - i * 0.055) / 0.55));
                n.group.position.copy(n.base);
                n.group.position.y += Math.sin(t * 0.62 + n.phase) * 0.06;
                n.group.rotation.y = t * 0.16 + n.phase;
                n.group.rotation.z = Math.sin(t * 0.5 + n.phase) * 0.06;
                n.group.scale.setScalar((1 + e * 0.24) * (0.16 + 0.84 * st));
                n.lanternMat.emissiveIntensity = (1.15 + e * 1.9 + Math.sin(t * 1.7 + n.phase) * 0.05) * (0.5 + 0.5 * ent);
                n.glow.material.opacity = (0.28 + e * 0.46) * (0.3 + 0.7 * ent);
                n.glow.scale.setScalar(1.2 + e * 0.55);
            });

            memories.forEach((m, i) => {
                const appear = easeOut(clamp01((ent - i * 0.1) / 0.6));
                m.holder.position.y = m.baseY + Math.sin(t * 0.55 + m.phase) * 0.075;
                m.holder.rotation.x = Math.sin(t * 0.42 + m.phase) * 0.035;
                m.holder.scale.setScalar((0.18 + 0.82 * appear) * (1 + memoryPulse * 0.05 + Math.sin(t * 0.85 + m.phase) * 0.015));
                m.cardMat.opacity = 0.68 + memoryPulse * 0.32;
                m.frameMat.opacity = 0.3 + memoryPulse * 0.32 + appear * 0.2;
                m.glow.material.opacity = (0.1 + memoryPulse * 0.17) * appear;
                m.glow.scale.setScalar(1.35 + memoryPulse * 0.2);
            });

            for (const edge of edges) {
                const ea = edge.a < 0 ? coreEnergy : nodes[edge.a].energy;
                const eb = nodes[edge.b].energy;
                edge.material.opacity = (edge.base + (ea + eb) * edge.gain) * (0.4 + 0.6 * ent);
            }

            bowlGlow.material.opacity = (0.34 + coreEnergy * 0.34 + Math.sin(t * 1.4) * 0.025) * (0.3 + 0.7 * ent);
            bowlGlow.scale.setScalar(3.8 + coreEnergy * 0.9);
            bowlLight.intensity = (lowPower ? 10 : 16) * (1 + coreEnergy * 0.8) * (0.4 + 0.6 * ent);
            teaMat.color.setRGB(1.0, 0.66 + coreEnergy * 0.1, 0.36 + coreEnergy * 0.14);
            bowl.rotation.y = Math.sin(t * 0.3) * 0.02;

            steamSprites.forEach((sprite, i) => {
                const cycle = (t * 0.17 + i * 0.73) % 2.1;
                const k = cycle / 2.1;
                sprite.position.set(sprite.userData.baseX * (1 + k * 0.8) + Math.sin(t * 0.6 + i) * 0.05, -0.7 + k * 0.72, Math.cos(t * 0.4 + i) * 0.06);
                const scale = 0.26 + k * 0.42;
                sprite.scale.set(scale, scale, 1);
                sprite.material.opacity = Math.sin(Math.min(1, k) * Math.PI) * 0.16 * ent;
            });
        }

        return {
            group, pickables, look, update, onClick, enter, exit,
            distWide: 1.0, distNarrow: 1.3, targetWide: 1.95, targetNarrow: 2.12
        };
    }

    /* ======================================================================
       05 · 玩 —— 玲珑星盘
       ====================================================================== */

    function createPlayWorld() {
        const group = new THREE.Group();
        group.position.set(0, 1.95, 0);

        const backdrop = makeBackdrop({ zenith: '#041015', horizon: '#0f2a31', accent: '#4fe0b0', seed: 11.4 });
        group.add(backdrop.mesh);

        const dust = makeDust({ count: lowPower ? 60 : 100, rMin: 3.8, rMax: 11, colors: ['#9ff0cf', '#7fdbe8', '#ffe0a8'], size: 0.1, opacity: 0.58 });
        group.add(dust);

        const coreGlow = addGlow(group, 0x65e6bd, 4.2, 0.42, 0, 0, -0.2);
        const coreAura = addGlow(group, 0x6e8dff, 8.0, 0.18, 0, 0, -0.5);
        const crystalMat = new THREE.MeshStandardMaterial({ color: 0xc9ffe4, emissive: 0x43d6ad, emissiveIntensity: 1.7, roughness: 0.2, metalness: 0.25, envMapIntensity: 1.25, flatShading: true });
        const crystal = add(new THREE.Mesh(new THREE.IcosahedronGeometry(0.52, 0), crystalMat), group);
        crystal.userData.pick = 'playCore';
        const crystalWire = add(new THREE.Mesh(new THREE.IcosahedronGeometry(0.68, 0), new THREE.MeshBasicMaterial({ color: 0xa6f5dc, wireframe: true, transparent: true, opacity: 0.34, blending: THREE.AdditiveBlending, depthWrite: false })), group);
        const crystalLight = new THREE.PointLight(0x7fe9c8, lowPower ? 7 : 11, 10, 2);
        group.add(crystalLight);

        const ringDefs = [
            { radius: 1.56, tube: 0.056, color: 0x9de6c4, emissive: 0x36c998, tilt: [0.46, 0.0, 0.16], step: 2, beads: 6, speed: 1.0 },
            { radius: 2.06, tube: 0.045, color: 0x91dcee, emissive: 0x279ec0, tilt: [-0.56, 0.22, 0.72], step: 3, beads: 6, speed: -0.85 },
            { radius: 2.56, tube: 0.036, color: 0xe9c98f, emissive: 0xb17a34, tilt: [1.04, -0.28, -0.28], step: 1, beads: 6, speed: 0.7 }
        ];

        const rings = [];
        const pickables = [crystal];

        ringDefs.forEach((def, i) => {
            const tilt = new THREE.Group();
            tilt.rotation.set(def.tilt[0], def.tilt[1], def.tilt[2]);
            group.add(tilt);

            const spin = new THREE.Group();
            spin.rotation.y = def.step * (Math.PI * 2 / def.beads);
            tilt.add(spin);

            const mat = new THREE.MeshStandardMaterial({ color: def.color, emissive: def.emissive, emissiveIntensity: 0.52, roughness: 0.26, metalness: 0.72, envMapIntensity: 1.3 });
            const ring = add(new THREE.Mesh(new THREE.TorusGeometry(def.radius, def.tube, 10, 168), mat), spin);
            ring.rotation.x = Math.PI / 2;

            const pick = add(new THREE.Mesh(new THREE.TorusGeometry(def.radius, 0.24, 6, 48), new THREE.MeshBasicMaterial({ transparent: true, opacity: 0, depthWrite: false, colorWrite: false })), spin);
            pick.rotation.x = Math.PI / 2;
            pick.userData = { pick: 'playRing', ringIndex: i };
            pickables.push(pick);

            const beads = [];
            for (let b = 0; b < def.beads; b++) {
                const a = (b / def.beads) * Math.PI * 2;
                const special = b === 0;
                const beadMat = new THREE.MeshStandardMaterial({
                    color: special ? 0xffe2ae : def.color,
                    emissive: special ? 0xffb45c : def.emissive,
                    emissiveIntensity: special ? 1.8 : 0.8,
                    roughness: 0.24,
                    metalness: 0.5,
                    envMapIntensity: 1.2,
                    flatShading: true
                });
                const bead = add(new THREE.Mesh(new THREE.OctahedronGeometry(special ? 0.145 : 0.085, 0), beadMat), spin, Math.cos(a) * def.radius, 0, Math.sin(a) * def.radius);
                bead.rotation.y = a;
                beads.push({ mesh: bead, mat: beadMat, special, a });
                if (special) {
                    addGlow(spin, 0xffd08d, 0.95, 0.48, Math.cos(a) * def.radius, 0, Math.sin(a) * def.radius);
                }
            }

            rings.push({
                def, tilt, spin, mat, beads,
                target: spin.rotation.y, energy: 0, flash: 0, beadAngle: 0
            });
        });

        // orbiting gem shards
        const shards = [];
        for (let i = 0; i < 6; i++) {
            const color = i % 2 ? 0xffdd9f : 0x99f0d5;
            const shard = new THREE.Mesh(new THREE.TetrahedronGeometry(0.09, 0), new THREE.MeshStandardMaterial({ color, emissive: color, emissiveIntensity: 0.7, roughness: 0.3, metalness: 0.4, flatShading: true }));
            shard.userData = { angle: i * 1.05, radius: 3.0 + (i % 3) * 0.28, y: Math.sin(i * 1.7) * 0.75, phase: i };
            group.add(shard);
            shards.push(shard);
        }

        const resonanceMat = new THREE.MeshBasicMaterial({ color: 0x9df2d4, transparent: true, opacity: 0, blending: THREE.AdditiveBlending, depthWrite: false, side: THREE.DoubleSide });
        const resonanceRing = add(new THREE.Mesh(new THREE.RingGeometry(0.965, 1, 96), resonanceMat), group, 0, 0, 0.1);
        resonanceRing.visible = false;

        let resonance = 0;
        let resonanceAge = 99;
        let corePulse = 0.4;
        let clickedSinceReset = new Set();
        let time = 0;
        let enterE = 1;
        function enter(p) { enterE = p; }
        function exit() {
            corePulse = Math.max(corePulse, 0.9);
            rings.forEach((r) => { r.flash = Math.max(r.flash, 0.75); });
        }

        const look = {
            bg: 0x04110f, fog: 0x071a18, fogDensity: 0.022,
            hemiSky: 0x58b9ae, hemiGround: 0x11181c, hemiIntensity: 0.6,
            moonColor: 0xa6f0e2, moonIntensity: 1.5,
            fillColor: 0x8b7bff, fillIntensity: 0.35,
            exposure: 1.12
        };

        function triggerResonance() {
            resonance = 1;
            resonanceAge = 0;
            resonanceRing.visible = true;
            corePulse = 1;
            clickedSinceReset = new Set();
            rings.forEach((r) => { r.flash = 1; });
        }

        function stepRing(index) {
            const ring = rings[index];
            ring.target += Math.PI * 2 / ring.def.beads;
            ring.energy = 1;
            ring.flash = 0.6;
            corePulse = Math.max(corePulse, 0.55);
            clickedSinceReset.add(index);
            if (clickedSinceReset.size >= rings.length) triggerResonance();
        }

        function onClick(hit) {
            if (hit.type === 'playRing') {
                stepRing(hit.object.userData.ringIndex);
                return true;
            }
            if (hit.type === 'playCore') {
                triggerResonance();
                return true;
            }
            return false;
        }

        function update(dt, t) {
            time = t;
            const ent = easeOut(enterE);
            backdrop.uniforms.uTime.value = t;
            dust.rotation.y += dt * 0.024;
            corePulse *= Math.exp(-dt * 1.25);
            resonance *= Math.exp(-dt * 1.05);

            crystal.rotation.y += dt * 0.35;
            crystal.rotation.x = Math.sin(t * 0.32) * 0.22;
            crystal.rotation.z = Math.cos(t * 0.28) * 0.16;
            const cs = (1 + corePulse * 0.09 + resonance * 0.16 + Math.sin(t * 1.3) * 0.018) * (0.25 + 0.75 * ent);
            crystal.scale.setScalar(cs);
            crystalWire.rotation.y -= dt * 0.22;
            crystalWire.rotation.x += dt * 0.12;
            crystalWire.scale.setScalar((1 + resonance * 0.12) * (0.25 + 0.75 * ent));
            crystalMat.emissiveIntensity = (1.55 + corePulse * 1.4 + resonance * 1.4) * (0.45 + 0.55 * ent);
            crystalLight.intensity = (lowPower ? 7 : 11) * (1 + corePulse * 0.8 + resonance * 0.6) * (0.35 + 0.65 * ent);
            coreGlow.material.opacity = (0.36 + corePulse * 0.16 + resonance * 0.22 + Math.sin(t * 1.4) * 0.025) * (0.3 + 0.7 * ent);
            coreGlow.scale.setScalar(4.2 + corePulse * 0.5 + resonance * 0.9);
            coreAura.material.opacity = (0.17 + resonance * 0.12) * (0.3 + 0.7 * ent);

            const damp = 1 - Math.exp(-dt * 4.5);
            rings.forEach((r, i) => {
                r.spin.rotation.y += (r.target - r.spin.rotation.y) * damp;
                r.energy *= Math.exp(-dt * 1.3);
                r.flash *= Math.exp(-dt * 1.7);
                const e = Math.max(r.energy * 0.55, r.flash);
                const appear = easeOut(clamp01((ent - i * 0.13) / 0.6));
                r.tilt.scale.setScalar(0.2 + 0.8 * appear);
                r.mat.emissiveIntensity = (0.5 + e * 1.1 + resonance * 1.0) * (0.4 + 0.6 * ent);
                r.tilt.rotation.y += dt * 0.02 * r.def.speed;
                r.beads.forEach((b) => {
                    b.mat.emissiveIntensity = ((b.special ? 1.7 : 0.78) + e * 1.7 + resonance * 1.1) * (0.4 + 0.6 * ent);
                    if (b.special) b.mesh.scale.setScalar(1 + e * 0.2 + resonance * 0.18);
                });
            });

            shards.forEach((shard, i) => {
                const d = shard.userData;
                const a = d.angle + t * 0.12 * (i % 2 ? 1 : -1);
                const appear = easeOut(clamp01((ent - i * 0.07) / 0.5));
                shard.position.set(Math.cos(a) * d.radius, d.y + Math.sin(t * 0.5 + d.phase) * 0.18, Math.sin(a) * d.radius);
                shard.rotation.x += dt * 0.4;
                shard.rotation.y += dt * 0.55;
                shard.scale.setScalar((0.2 + 0.8 * appear) * (1 + resonance * 0.25));
            });

            if (resonanceRing.visible) {
                resonanceAge += dt;
                const s = 2.8 + resonanceAge * 3.4;
                resonanceRing.scale.setScalar(s);
                resonanceMat.opacity = Math.max(0, 1 - resonanceAge / 1.5) * 0.62;
                if (resonanceAge > 1.5) resonanceRing.visible = false;
            }
        }

        return {
            group, pickables, look, update, onClick, enter, exit,
            distWide: 0.95, distNarrow: 1.22, targetWide: 1.95, targetNarrow: 2.05
        };
    }

    return [createListenWorld(), createWatchWorld(), createGatherWorld(), createPlayWorld()];
}
