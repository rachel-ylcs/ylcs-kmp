import * as THREE from './three.module.min.js';
import { createWorlds } from './worlds/index.js';

export function startScene(app) {

    const canvas = document.getElementById('yl-canvas');
    const stage = document.getElementById('yl-stage');
    if (!canvas || !stage) return;

    const renderer = new THREE.WebGLRenderer({
        canvas,
        antialias: true,
        alpha: false,
        stencil: false,
        powerPreference: 'high-performance'
    });
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.12;

    const coarse = window.matchMedia('(pointer: coarse)').matches;
    const lowPower = coarse || Math.min(window.innerWidth, window.innerHeight) < 700 || (navigator.hardwareConcurrency && navigator.hardwareConcurrency <= 4);
    const maxAniso = Math.min(8, renderer.capabilities.getMaxAnisotropy());
    if (!lowPower) {
        renderer.shadowMap.enabled = true;
        renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    }

    const scene = new THREE.Scene();
    scene.background = new THREE.Color(0x05070d);
    const fogColor = new THREE.Color(0x080b17);
    scene.fog = new THREE.FogExp2(fogColor, 0.024);

    const camera = new THREE.PerspectiveCamera(38, 1, 0.1, 180);
    const target = new THREE.Vector3(0, 2.15, 0);
    const moonWorld = new THREE.Vector3(1.7, 3.2, -3.1);
    const moonDir = moonWorld.clone().normalize();

    const size = { w: stage.clientWidth || window.innerWidth, h: stage.clientHeight || window.innerHeight };

    

    function makeTexture(w, h, draw, options = {}) {
        const c = document.createElement('canvas');
        c.width = w;
        c.height = h;
        const ctx = c.getContext('2d');
        draw(ctx, w, h);
        const texture = new THREE.CanvasTexture(c);
        if (options.srgb !== false) texture.colorSpace = THREE.SRGBColorSpace;
        if (options.wrap) texture.wrapS = texture.wrapT = THREE.RepeatWrapping;
        texture.anisotropy = maxAniso;
        texture.needsUpdate = true;
        return texture;
    }

    function glowTexture(inner = 'rgba(255,255,255,1)', mid = 'rgba(255,192,120,.55)', outer = 'rgba(255,150,70,0)') {
        return makeTexture(256, 256, (ctx, w, h) => {
            const g = ctx.createRadialGradient(w / 2, h / 2, 0, w / 2, h / 2, w / 2);
            g.addColorStop(0, inner);
            g.addColorStop(0.22, mid);
            g.addColorStop(0.55, 'rgba(255,150,80,.16)');
            g.addColorStop(1, outer);
            ctx.fillStyle = g;
            ctx.fillRect(0, 0, w, h);
        });
    }

    const softGlow = glowTexture();
    const dotTexture = makeTexture(64, 64, (ctx, w, h) => {
        const g = ctx.createRadialGradient(w / 2, h / 2, 0, w / 2, h / 2, w / 2);
        g.addColorStop(0, 'rgba(255,255,255,1)');
        g.addColorStop(0.28, 'rgba(255,255,255,.8)');
        g.addColorStop(0.65, 'rgba(255,255,255,.18)');
        g.addColorStop(1, 'rgba(255,255,255,0)');
        ctx.fillStyle = g;
        ctx.fillRect(0, 0, w, h);
    });

    function addGlow(parent, color, scale, opacity, x, y, z) {
        const material = new THREE.SpriteMaterial({
            map: softGlow,
            color,
            transparent: true,
            opacity,
            blending: THREE.AdditiveBlending,
            depthWrite: false,
            fog: false
        });
        const sprite = new THREE.Sprite(material);
        sprite.scale.set(scale, scale, 1);
        sprite.position.set(x, y, z);
        parent.add(sprite);
        return sprite;
    }

    

    const envTexture = makeTexture(512, 256, (ctx, w, h) => {
        const base = ctx.createLinearGradient(0, 0, 0, h);
        base.addColorStop(0, '#060915');
        base.addColorStop(0.42, '#13162e');
        base.addColorStop(0.54, '#1c1834');
        base.addColorStop(0.64, '#0a0c17');
        base.addColorStop(1, '#04050a');
        ctx.fillStyle = base;
        ctx.fillRect(0, 0, w, h);
        let g = ctx.createRadialGradient(w * 0.56, h * 0.34, 0, w * 0.56, h * 0.34, w * 0.25);
        g.addColorStop(0, 'rgba(146,132,255,.95)');
        g.addColorStop(0.42, 'rgba(86,80,180,.35)');
        g.addColorStop(1, 'rgba(60,50,120,0)');
        ctx.fillStyle = g;
        ctx.fillRect(0, 0, w, h);
        g = ctx.createRadialGradient(w * 0.37, h * 0.58, 0, w * 0.37, h * 0.58, w * 0.22);
        g.addColorStop(0, 'rgba(255,178,98,.85)');
        g.addColorStop(0.46, 'rgba(210,110,50,.26)');
        g.addColorStop(1, 'rgba(120,60,20,0)');
        ctx.fillStyle = g;
        ctx.fillRect(0, 0, w, h);
    });
    envTexture.mapping = THREE.EquirectangularReflectionMapping;
    const pmrem = new THREE.PMREMGenerator(renderer);
    const envTarget = pmrem.fromEquirectangular(envTexture);
    scene.environment = envTarget.texture;
    envTexture.dispose();
    pmrem.dispose();

    

    const hemi = new THREE.HemisphereLight(0x7781dc, 0x23130d, 0.72);
    scene.add(hemi);

    const moonLight = new THREE.DirectionalLight(0xbcc5ff, 2.75);
    moonLight.position.copy(moonDir).multiplyScalar(14);
    moonLight.target.position.set(0, 0.6, 0);
    scene.add(moonLight, moonLight.target);
    if (!lowPower) {
        moonLight.castShadow = true;
        moonLight.shadow.mapSize.set(1024, 1024);
        moonLight.shadow.camera.left = -6;
        moonLight.shadow.camera.right = 6;
        moonLight.shadow.camera.top = 6;
        moonLight.shadow.camera.bottom = -6;
        moonLight.shadow.camera.near = 2;
        moonLight.shadow.camera.far = 30;
        moonLight.shadow.bias = -0.0006;
        moonLight.shadow.normalBias = 0.035;
    }

    const coolFill = new THREE.DirectionalLight(0x4d6cb5, 0.55);
    coolFill.position.set(-7, 4.5, 6.5);
    scene.add(coolFill);

    

    const extras = createWorlds({ THREE, lowPower, makeTexture, addGlow, softGlow, dotTexture, basePath: 'assets/media/figures/' });
    extras.forEach((extra) => {
        extra.group.visible = false;
        scene.add(extra.group);
    });

    const worlds = [
        {
            id: 'bixi', name: '碧溪水', index: '00', accent: '#a9d8ea',
            accentSoft: 'rgba(169,216,234,.16)', accentLine: 'rgba(169,216,234,.45)',
            title: '碧溪水', titleLen: 3, weather: 'snow',
            line: '晚安，好梦。', note: '名姓化入碧溪水 · 留与春风辨认',
            showActions: true,
            focus: [0, 1.95, 0],
            extra: extras[0]
        },
        {
            id: 'liuli', name: '琉璃', index: '01', accent: '#f0b6dc',
            accentSoft: 'rgba(240,182,220,.16)', accentLine: 'rgba(240,182,220,.45)',
            title: '琉璃', titleLen: 2, weather: 'feather',
            line: '月亮坠入剔透的寂静的琉璃。', note: '词 商连 · 曲 银临 · 《琉璃》2020',
            showActions: false,
            focus: [0, 1.95, 0],
            extra: extras[1]
        },
        {
            id: 'chunye', name: '你奔向春野', index: '02', accent: '#f7a9c2',
            accentSoft: 'rgba(247,169,194,.16)', accentLine: 'rgba(247,169,194,.45)',
            title: '你奔向春野', titleLen: 5, weather: 'petal',
            line: '最盛大破茧，是与自己告别。', note: '词 商连 · 曲 银临 · 《山色有无中》2024',
            showActions: false,
            focus: [0, 1.95, 0],
            extra: extras[2]
        },
        {
            id: 'fuying', name: '腐草为萤', index: '03', accent: '#ffb454',
            accentSoft: 'rgba(255,180,84,.16)', accentLine: 'rgba(255,180,84,.46)',
            title: '腐草为萤', titleLen: 4, weather: 'firefly',
            line: '季夏三月，腐草为萤。', note: '词 择荇 · 曲 银临/灰原穷 · 《腐草为萤》2013',
            showActions: false,
            focus: [0, 1.95, 0],
            extra: extras[3]
        },
        {
            id: 'wutixue', name: '无题雪', index: '04', accent: '#ebaebc',
            accentSoft: 'rgba(235,174,188,.16)', accentLine: 'rgba(235,174,188,.46)',
            title: '无题雪', titleLen: 3, weather: 'snow',
            line: '风雪连山，伞下有故人。', note: '词 慕清明 · 曲 银临 · 《风花雪月》2019',
            showActions: false,
            focus: [0, 1.95, 0],
            extra: extras[4]
        },
        {
            id: 'bulaomeng', name: '不老梦', index: '05', accent: '#f0c56a',
            accentSoft: 'rgba(240,197,106,.16)', accentLine: 'rgba(240,197,106,.46)',
            title: '不老梦', titleLen: 3, weather: 'gold',
            line: '灯河入梦，此愿不老。', note: '词 慕清明 · 曲 银临 · 《蚍蜉渡海》2017',
            showActions: false,
            focus: [0, 1.95, 0],
            extra: extras[5]
        }
    ];

    for (let i = 0; i < worlds.length; i++) {
        const world = worlds[i];
        world.focusVec = new THREE.Vector3(world.focus[0], world.focus[1], world.focus[2]);
        if (world.extra) {
            const extra = world.extra;
            world.look = extra.look;
            world.sky = extra.sky;
            world.mist = extra.mist;
            world.dive = extra.dive;
            world.distWide = extra.distWide;
            world.distNarrow = extra.distNarrow;
            world.targetWide = extra.targetWide;
            world.targetNarrow = extra.targetNarrow;
        }
    }
    

    const mistScene = new THREE.Scene();
    const mistCamera = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1);
    const mistMaterial = new THREE.ShaderMaterial({
        transparent: true,
        depthTest: false,
        depthWrite: false,
        toneMapped: false,
        uniforms: {
            uP: { value: 0 },
            uFlash: { value: 0 },
            uTime: { value: 0 },
            uDir: { value: 1 },
            uTintMix: { value: 0.5 },
            uSpark: { value: 1 },
            uGlowA: { value: new THREE.Color('#8fd6e0') },
            uGlowB: { value: new THREE.Color('#f2d78a') }
        },
        vertexShader:  `
            varying vec2 vUv;
            void main() {
                vUv = uv;
                gl_Position = vec4(position.xy, 0.0, 1.0);
            }
        `,
        fragmentShader:  `
            uniform float uP;
            uniform float uFlash;
            uniform float uTime;
            uniform float uDir;
            uniform float uTintMix;
            uniform float uSpark;
            uniform vec3 uGlowA;
            uniform vec3 uGlowB;
            varying vec2 vUv;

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
                for (int i = 0; i < 5; i++) {
                    v += a * noise(p);
                    p = p * 2.03 + vec2(9.2, 4.1);
                    a *= 0.5;
                }
                return v;
            }

            void main() {
                vec2 uv = vUv;
                vec2 c = (uv - 0.5) * vec2(1.55, 1.0);
                float r = length(c);
                vec2 q = vec2(uv.x * 1.3 + uv.y * 0.25, uv.y * 1.12);
                float n = fbm(q * vec2(2.8, 2.0) + vec2(uDir * 0.8, uTime * 0.06) + vec2(3.1, 1.7));
                float n2 = fbm(q * vec2(6.0, 3.4) - vec2(uTime * 0.09, uP * 2.0) + vec2(8.2, 2.4));

                vec3 tint = mix(uGlowA, uGlowB, clamp(uTintMix + (uv.y - 0.5) * 0.55 + (n - 0.5) * 0.5, 0.0, 1.0));
                float cloud = smoothstep(0.28, 0.74, n);

                float flash = pow(uFlash, 0.85);
                float veil = smoothstep(0.55, 1.0, r) * 0.34 * sin(clamp(uP, 0.0, 1.0) * 3.14159);
                float alpha = flash * (0.86 + 0.12 * cloud) + veil;
                alpha = clamp(alpha, 0.0, 0.975);

                float grow = sin(clamp(uP, 0.0, 1.0) * 3.14159);
                float ringR = mix(0.04, 0.66, grow);
                float bloom = exp(-pow((r - ringR) * 6.5, 2.0)) * (0.10 + 0.3 * flash + 0.18 * grow);
                float spark = step(1.0 - 0.014 * uSpark, hash(floor(q * vec2(180.0, 105.0)) + floor(uP * 13.0))) * (0.2 + 0.8 * grow);

                vec3 col = mix(vec3(0.006, 0.008, 0.018), tint * 0.07, cloud * 0.6 + flash * 0.1);
                col += tint * bloom * 0.5;
                col += vec3(1.0, 0.88, 0.68) * spark * bloom * 0.35;

                gl_FragColor = vec4(col, alpha);
                #include <colorspace_fragment>
            }
        `
    });
    mistScene.add(new THREE.Mesh(new THREE.PlaneGeometry(2, 2), mistMaterial));

    

    const mainEl = document.getElementById('yl-main');
    const kickerEl = document.getElementById('yl-kicker');
    const titleEl = document.getElementById('yl-title');
    const captionEl = document.getElementById('yl-caption');
    const lineEl = document.getElementById('yl-caption-line');
    const noteEl = document.getElementById('yl-caption-note');
    const actionsEl = document.getElementById('yl-actions');
    const leavesEl = document.querySelector('.yl-leaves');
    const kickerNumEl = kickerEl?.querySelector('b') || null;
    const kickerNameEl = kickerEl?.querySelector('em') || null;
    const navButtons = Array.from(document.querySelectorAll('.yl-chapter'));

    const escapeHtml = (value) => String(value).replace(/[&<>"']/g, (ch) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[ch]));

    let activeWorld = 0;
    let pendingWorld = -1;
    let queuedWorld = null;
    let transitioning = false;
    let transitionTime = 0;
    let transitionSwitched = false;
    let transitionDir = 1;
    let transitionP = 0;
    let lastWheelSwitch = 0;
    let transitionMistStyle = null;
    let transitionDiveStyle = null;
    const DEFAULT_MIST = { flash: 1, flashWidth: 0.24, tintMix: 0.5, spark: 1 };
    const DEFAULT_DIVE = { depth: 1, drop: 0.05, side: 0, roll: 0 };
    const TRANS_OUT = 0.9;
    const TRANS_IN = 1.05;
    const transFromPos = new THREE.Vector3();
    const transFromLook = new THREE.Vector3();
    const transSrcFocus = new THREE.Vector3();
    const transDstFocus = new THREE.Vector3();
    const transDiveDir = new THREE.Vector3();
    const transDivePos = new THREE.Vector3();
    const transOrbitPos = new THREE.Vector3();
    const transLook = new THREE.Vector3();
    const cameraLook = new THREE.Vector3(0, 2.15, 0);

    function markNav(index) {
        navButtons.forEach((button, i) => {
            const active = i === index;
            button.classList.toggle('is-active', active);
            if (active) button.setAttribute('aria-current', 'true');
            else button.removeAttribute('aria-current');
        });
    }

    function updateCopy(world, index, entering) {
        if (kickerNumEl) kickerNumEl.textContent = world.index;
        if (kickerNameEl) kickerNameEl.textContent = world.name;
        if (titleEl) titleEl.innerHTML = `${escapeHtml(world.title)}<span class="yl-title__dot yl-title__dot--accent">。</span>`;
        if (lineEl) lineEl.textContent = world.line || '';
        if (noteEl) noteEl.textContent = world.note || '';
        if (captionEl) captionEl.hidden = !(world.line || world.note);
        if (actionsEl) actionsEl.hidden = !world.showActions;
        if (mainEl) {
            mainEl.dataset.layout = world.showActions ? 'hero' : 'chapter';
            mainEl.dataset.len = String(world.titleLen || 4);
            mainEl.classList.remove('is-enter');
            if (entering) {
                void mainEl.offsetWidth;
                mainEl.classList.add('is-enter');
            }
        }
        app.style.setProperty('--yl-accent', world.accent);
        app.style.setProperty('--yl-accent-2', world.accentSoft || 'rgba(143,214,224,.14)');
        app.style.setProperty('--yl-accent-3', world.accentLine || 'rgba(143,214,224,.42)');
        app.dataset.world = world.id;
        document.title = index === 0 ? '银临茶舍 · 晚安，好梦' : `银临茶舍 · ${world.name}`;
        markNav(index);
        if (leavesEl) leavesEl.dataset.weather = world.weather;
    }

    function applyWorld(index, syncHash = true, entering = false) {
        activeWorld = index;
        app.classList.remove('is-transitioning');
        const world = worlds[index];
        extras.forEach((extra) => {
            const on = extra === world.extra;
            extra.group.visible = on;
            extra.group.position.set(0, 1.95, 0);
            extra.group.rotation.set(0, 0, 0);
            if (on) {
                extra.group.scale.setScalar(entering ? 0.86 : 1);
                if (entering) extra.group.rotation.y = transitionDir * 0.34;
                extra.activate?.();
                extra.enter?.(entering ? 0 : 1);
            } else {
                extra.group.scale.setScalar(1);
            }
        });
        const look = world.look;
        scene.background.setHex(look.bg);
        scene.fog.color.setHex(look.fog);
        scene.fog.density = look.fogDensity;
        hemi.color.setHex(look.hemiSky);
        hemi.groundColor.setHex(look.hemiGround);
        hemi.intensity = look.hemiIntensity;
        moonLight.color.setHex(look.moonColor);
        moonLight.intensity = look.moonIntensity;
        coolFill.color.setHex(look.fillColor);
        coolFill.intensity = look.fillIntensity;
        renderer.toneMappingExposure = look.exposure;

        orbitTime = 0;
        nextActionTime = 2.4 + Math.random() * 2.2;
        lastAction = -1;
        target.y = size.aspect < 0.8 ? world.targetNarrow : world.targetWide;

        world.extra?.update(0, elapsed);
        updateCopy(world, index, entering);
        if (syncHash) {
            try {
                history.replaceState(null, '', `#${world.id}`);
            } catch (error) {
                location.hash = world.id;
            }
        }
    }

    function requestWorld(rawIndex, dir = 0, focusNav = false) {
        const index = ((rawIndex % worlds.length) + worlds.length) % worlds.length;
        if (transitioning) {
            queuedWorld = index === pendingWorld ? null : { index, dir, focusNav };
            return;
        }
        if (index === activeWorld) {
            markNav(index);
            if (focusNav) navButtons[index]?.focus({ preventScroll: true });
            return;
        }
        pendingWorld = index;
        transitionDir = dir !== 0 ? dir : (index > activeWorld ? 1 : -1);
        transitionMistStyle = worlds[index].mist || DEFAULT_MIST;
        transitionDiveStyle = worlds[index].dive || DEFAULT_DIVE;
        transitioning = true;
        transitionTime = 0;
        transitionSwitched = false;
        transitionP = 0;
        transFromPos.copy(camera.position);
        transFromLook.copy(cameraLook);
        transSrcFocus.copy(worlds[activeWorld].focusVec);
        transDstFocus.copy(worlds[index].focusVec);
        markNav(index);
        app.classList.add('is-transitioning');
        mistMaterial.uniforms.uGlowA.value.set(worlds[activeWorld].accent);
        mistMaterial.uniforms.uGlowB.value.set(worlds[index].accent);
        mistMaterial.uniforms.uTintMix.value = transitionMistStyle.tintMix ?? 0.5;
        mistMaterial.uniforms.uSpark.value = transitionMistStyle.spark ?? 1;
        mistMaterial.uniforms.uDir.value = transitionDir;
        mistMaterial.uniforms.uP.value = 0;
        mistMaterial.uniforms.uFlash.value = 0;
        mistMaterial.uniforms.uTime.value = 0;
        if (focusNav) navButtons[index]?.focus({ preventScroll: true });
    }

    function applyExit(p, world) {
        if (!world) return;
        const e = p * p;
        if (world.extra) {
            const g = world.extra.group;
            g.scale.setScalar(1 + 0.2 * e);
            g.rotation.y = transitionDir * 0.46 * e;
            g.position.y = 1.95 + 0.16 * e;
            g.position.z = 0.35 * e;
        }
    }

    function applyEntrance(e, world) {
        if (!world) return;
        if (world.extra) {
            const g = world.extra.group;
            g.position.set(0, 1.95 - (1 - e) * 0.34, 0.32 * (1 - e));
            g.scale.setScalar(0.86 + 0.14 * e);
            g.rotation.y = transitionDir * (1 - e) * 0.34;
            world.extra.enter?.(e);
        }
    }

    function finishTransition() {
        transitioning = false;
        app.classList.remove('is-transitioning');
        transitionP = 0;
        pendingWorld = -1;
        mistMaterial.uniforms.uP.value = 0;
        mistMaterial.uniforms.uFlash.value = 0;
        applyEntrance(1, worlds[activeWorld]);
        extras.forEach((extra) => {
            extra.group.position.set(0, 1.95, 0);
            extra.group.scale.setScalar(1);
            extra.group.rotation.set(0, 0, 0);
            extra.enter?.(1);
        });
        lastWheelSwitch = performance.now();
        const next = queuedWorld;
        queuedWorld = null;
        if (next) requestWorld(next.index, next.dir, next.focusNav);
    }

    function updateTransition(dt) {
        if (!transitioning) return;
        transitionTime += dt;
        if (!transitionSwitched) {
            const p = clamp(transitionTime / TRANS_OUT, 0, 1);
            transitionP = p * 0.5;
            applyExit(p, worlds[activeWorld]);
            if (transitionTime >= TRANS_OUT) {
                transitionSwitched = true;
                applyWorld(pendingWorld, true, true);
                transitionP = 0.5;
                applyEntrance(0, worlds[activeWorld]);
            }
        } else {
            const q = clamp((transitionTime - TRANS_OUT) / TRANS_IN, 0, 1);
            transitionP = 0.5 + q * 0.5;
            applyEntrance(q, worlds[activeWorld]);
            if (q >= 1) {
                finishTransition();
                return;
            }
        }
        mistMaterial.uniforms.uP.value = transitionP;
        mistMaterial.uniforms.uTime.value = elapsed;
        const mistStyle = transitionMistStyle || DEFAULT_MIST;
        const flashWidth = mistStyle.flashWidth || 0.24;
        const flashGain = mistStyle.flash ?? 1;
        const flashAge = Math.abs(transitionTime - TRANS_OUT);
        const baseFlash = Math.max(0, 1 - flashAge / flashWidth);
        const smoothFlash = baseFlash * baseFlash * (3 - 2 * baseFlash);
        mistMaterial.uniforms.uFlash.value = smoothFlash * flashGain;
    }

    navButtons.forEach((button, i) => {
        button.addEventListener('click', () => requestWorld(i));
        button.addEventListener('keydown', (event) => {
            if (event.key !== 'ArrowUp' && event.key !== 'ArrowDown') return;
            event.preventDefault();
            event.stopPropagation();
            const dir = event.key === 'ArrowDown' ? 1 : -1;
            requestWorld((i + dir + worlds.length) % worlds.length, dir, true);
        });
    });

    const hashAliases = {
        home: 'bixi', tea: 'bixi', news: 'bixi', watch: 'bixi',
        listen: 'bixi', music: 'bixi', gallery: 'bixi', gather: 'bixi', play: 'bixi', bixi: 'bixi',
        yiming: 'wutixue', fengdong: 'bulaomeng', shifengdong: 'bulaomeng', bulaomeng: 'bulaomeng'
    };
    const hashToIndex = (hash) => {
        const raw = (hash || '').replace(/^#/, '').toLowerCase();
        if (!raw) return 0;
        const key = hashAliases[raw] || raw;
        return worlds.findIndex((world) => world.id === key);
    };
    window.addEventListener('hashchange', () => {
        const index = hashToIndex(location.hash);
        if (index < 0) return;
        const raw = (location.hash || '').replace(/^#/, '').toLowerCase();
        if (raw && raw !== worlds[index].id) {
            try {
                history.replaceState(null, '', `#${worlds[index].id}`);
            } catch (error) {
                location.hash = worlds[index].id;
            }
        }
        requestWorld(index);
    });

    let baseR = 12;
    let orbitTime = 0;
    let nextActionTime = 0;
    let lastAction = -1;
    const clamp = (v, a, b) => Math.max(a, Math.min(b, v));

    const railListEl = document.querySelector('.yl-chapters__list');
    const railSvgEl = document.querySelector('.yl-chapters__rail');
    const railPathEl = railSvgEl?.querySelector('path') || null;

    function syncRailPath() {
        if (!railListEl || !railSvgEl || !railPathEl) return;
        const cs = getComputedStyle(railListEl);
        const pad = parseFloat(cs.getPropertyValue('--rail-pad')) || 22;
        const step = parseFloat(cs.getPropertyValue('--rail-step')) || 62;
        const h = parseFloat(cs.getPropertyValue('--rail-h')) || 356;
        railSvgEl.setAttribute('viewBox', `0 0 64 ${h}`);
        railPathEl.setAttribute('d', `M36 ${pad} Q 1 ${pad + step * 2.5} 36 ${pad + step * 5}`);
    }

    function resize() {
        const w = stage.clientWidth || window.innerWidth;
        const h = stage.clientHeight || window.innerHeight;
        if (!w || !h) return;
        size.w = w;
        size.h = h;
        renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, lowPower ? 1.5 : 1.75));
        renderer.setSize(w, h, false);
        const aspect = w / h;
        size.aspect = aspect;
        if (aspect < 1) baseR = THREE.MathUtils.lerp(16.9, 14.9, clamp((aspect - 0.45) / 0.55, 0, 1));
        else baseR = THREE.MathUtils.lerp(14.9, 13.0, clamp((aspect - 1) / 0.65, 0, 1));
        const currentWorld = worlds[activeWorld] || worlds[0];
        target.y = aspect < 0.8 ? currentWorld.targetNarrow : currentWorld.targetWide;

        if (aspect >= 1.15) {
            const shift = aspect >= 1.45 ? 1.26 : THREE.MathUtils.lerp(1.1, 1.26, (aspect - 1.15) / 0.3);
            const fullW = w * shift;
            camera.aspect = fullW / h;
            camera.setViewOffset(fullW, h, 0, 0, w, h);
        } else {
            camera.clearViewOffset();
            camera.aspect = aspect;
        }
        camera.updateProjectionMatrix();
        syncRailPath();
    }
    resize();
    window.addEventListener('resize', resize, { passive: true });
    window.addEventListener('resize', syncRailPath, { passive: true });

    canvas.addEventListener('wheel', (event) => {
        if (event.ctrlKey || event.metaKey) return;
        event.preventDefault();
        const ms = performance.now();
        if (transitioning || ms - lastWheelSwitch < 900) return;
        const delta = Math.abs(event.deltaY) >= Math.abs(event.deltaX) ? event.deltaY : event.deltaX;
        if (Math.abs(delta) < 6) return;
        const dir = delta > 0 ? 1 : -1;
        lastWheelSwitch = ms;
        requestWorld((activeWorld + dir + worlds.length) % worlds.length, dir);
    }, { passive: false });

    window.addEventListener('keydown', (event) => {
        const dialog = document.getElementById('yl-download');
        if (dialog?.open || event.metaKey || event.ctrlKey || event.altKey) return;
        const tag = event.target && event.target.tagName;
        if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return;

        if (event.key >= '1' && event.key <= '6') {
            requestWorld(Number(event.key) - 1, 0, true);
            event.preventDefault();
            return;
        }
        if (event.key === '0') {
            requestWorld(0, 0, true);
            event.preventDefault();
            return;
        }
        if (event.key === 'PageDown' || event.key === 'PageUp') {
            const dir = event.key === 'PageDown' ? 1 : -1;
            requestWorld((activeWorld + dir + worlds.length) % worlds.length, dir, true);
            event.preventDefault();
            return;
        }
    });

    let elapsed = 0;
    let lastFrame = performance.now();
    let firstFrame = true;

    function updateCamera() {
        const t = orbitTime;
        const narrow = size.aspect < 0.8;
        const theta = 0.12 + Math.sin(t * 0.42) * (narrow ? 0.065 : 0.12);
        const phi = 1.34 + (1 - Math.cos(t * 0.31)) * 0.014;
        const world = worlds[activeWorld];
        target.y = narrow ? world.targetNarrow : world.targetWide;
        const r = baseR * (size.aspect < 1 ? world.distNarrow : world.distWide);
        const sinPhi = Math.sin(phi);
        const orbitX = target.x + r * sinPhi * Math.sin(theta);
        const orbitY = target.y + r * Math.cos(phi);
        const orbitZ = target.z + r * sinPhi * Math.cos(theta);
        transLook.copy(target);

        if (transitioning) {
            const dive = transitionDiveStyle || DEFAULT_DIVE;
            if (!transitionSwitched) {
                const p = clamp(transitionTime / TRANS_OUT, 0, 1);
                const e = p < 0.5 ? 4 * p * p * p : 1 - Math.pow(-2 * p + 2, 3) / 2;
                transDiveDir.copy(transFromPos).sub(transSrcFocus);
                const dist = Math.max(0.001, transDiveDir.length());
                transDiveDir.divideScalar(dist);
                const diveDist = Math.min(0.6, dist * 0.1) * dive.depth;
                transDivePos.copy(transSrcFocus).addScaledVector(transDiveDir, diveDist);
                transDivePos.y -= dive.drop * e;
                transDivePos.x += dive.side * e;
                camera.position.lerpVectors(transFromPos, transDivePos, e);
                cameraLook.lerpVectors(transFromLook, transSrcFocus, e);
                camera.lookAt(cameraLook);
                camera.rotateZ(dive.roll * e);
                return;
            }
            const q = clamp((transitionTime - TRANS_OUT) / TRANS_IN, 0, 1);
            const e = 1 - Math.pow(1 - q, 3);
            transOrbitPos.set(orbitX, orbitY, orbitZ);
            transDiveDir.copy(transOrbitPos).sub(transDstFocus);
            const dist = Math.max(0.001, transDiveDir.length());
            transDiveDir.divideScalar(dist);
            const startDist = Math.min(0.85, dist * 0.11) * dive.depth;
            transDivePos.copy(transDstFocus).addScaledVector(transDiveDir, startDist);
            transDivePos.y -= dive.drop * (1 - e);
            transDivePos.x += dive.side * (1 - e);
            camera.position.lerpVectors(transDivePos, transOrbitPos, e);
            cameraLook.lerpVectors(transDstFocus, transLook, e);
            camera.lookAt(cameraLook);
            camera.rotateZ(dive.roll * (1 - e));
            return;
        }

        camera.position.copy(transOrbitPos.set(orbitX, orbitY, orbitZ));
        cameraLook.copy(transLook);
        camera.lookAt(cameraLook);
        world.extra?.kickCamera?.(camera);
    }

    function frame(ms) {
        window.requestAnimationFrame(frame);
        const wallDt = Math.max(0, (ms - lastFrame) / 1000);
        const dt = Math.min(0.06, wallDt);
        lastFrame = ms;
        if (dt > 0) {
            elapsed += dt;
            orbitTime += dt;
            if (transitioning) updateTransition(Math.min(0.3, wallDt));
            const extra = worlds[activeWorld].extra;
            if (!transitioning && orbitTime >= nextActionTime && extra?.actions.length) {
                const count = extra.actions.length;
                let index = 0;
                if (lastAction >= 0 && count > 1) {
                    index = Math.floor(Math.random() * (count - 1));
                    if (index >= lastAction) index++;
                }
                extra.actions[index]();
                lastAction = index;
                nextActionTime = orbitTime + 9.5 + Math.random() * 5;
            }
            extra?.update(dt, elapsed);
        }

        updateCamera();
        worlds[activeWorld].extra?.place?.(camera, renderer);
        renderer.render(scene, camera);

        if (transitioning && mistMaterial.uniforms.uP.value > 0.0001) {
            renderer.autoClear = false;
            renderer.clearDepth();
            renderer.render(mistScene, mistCamera);
            renderer.autoClear = true;
        }

        if (firstFrame) {
            firstFrame = false;
            app.classList.add('has-webgl', 'is-ready');
        }
    }

    const startIndex = hashToIndex(location.hash);
    applyWorld(Math.max(0, startIndex), false);
    if (startIndex >= 0 && location.hash && location.hash.toLowerCase() !== `#${worlds[startIndex].id}`) {
        try {
            history.replaceState(null, '', `#${worlds[startIndex].id}`);
        } catch (error) {
            location.hash = worlds[startIndex].id;
        }
    }
    updateCamera();
    window.requestAnimationFrame(frame);
}
