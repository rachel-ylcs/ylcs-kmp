import * as THREE from './three.module.min.js';
import { createExtraWorlds } from './landing-worlds.js';

const app = document.querySelector('.yl-app');

if (app) {
    const storedMotion = (() => {
        try {
            return localStorage.getItem('yl-motion');
        } catch (error) {
            return null;
        }
    })();
    // 默认开启动效。系统“减少动态效果”不再直接冻结整页，改由页脚开关控制并记忆，
    // 否则在关闭了系统动画的 Windows 上会看不到任何场景动画与转场。
    let motionOff = storedMotion === 'off';
    const motionListeners = [];

    const syncMotionButtons = () => {
        document.querySelectorAll('[data-motion-toggle]').forEach((button) => {
            button.setAttribute('aria-pressed', motionOff ? 'false' : 'true');
            button.title = motionOff ? '开启动效' : '关闭场景动效';
            const label = button.querySelector('[data-motion-label]');
            if (label) label.textContent = motionOff ? '动效 · 关' : '动效 · 开';
        });
    };

    const setMotionOff = (off, persist = true) => {
        motionOff = off;
        document.documentElement.classList.toggle('yl-motion-off', motionOff);
        syncMotionButtons();
        if (persist) {
            try {
                localStorage.setItem('yl-motion', motionOff ? 'off' : 'on');
            } catch (error) {
                // 隐私模式下无法持久化时仅本次会话生效
            }
        }
        motionListeners.forEach((listener) => listener(motionOff));
    };

    const hideHint = () => {
        document.getElementById('yl-hint')?.classList.add('is-hidden');
    };

    setupOverlay();

    try {
        startScene();
    } catch (error) {
        console.warn('[yinlin] WebGL scene unavailable, using CSS fallback.', error);
        app.classList.add('is-fallback');
        hideHint();
    }

    function setupOverlay() {
        const dialog = document.getElementById('yl-download');
        const title = document.getElementById('yl-download-title');
        const openers = Array.from(document.querySelectorAll('[data-open-download]'));
        const closers = Array.from(document.querySelectorAll('[data-close-download]'));
        let lastTrigger = null;

        const setExpanded = (value) => openers.forEach((button) => button.setAttribute('aria-expanded', value));

        openers.forEach((button) => {
            button.addEventListener('click', () => {
                if (!dialog || typeof dialog.showModal !== 'function' || dialog.open) return;
                lastTrigger = button;
                hideHint();
                dialog.showModal();
                setExpanded('true');
                window.requestAnimationFrame(() => title?.focus({ preventScroll: true }));
            });
        });

        closers.forEach((button) => button.addEventListener('click', () => dialog?.close()));

        if (dialog) {
            dialog.addEventListener('click', (event) => {
                if (event.target === dialog) dialog.close();
            });
            dialog.addEventListener('keydown', (event) => {
                if (event.key !== 'Tab') return;
                const focusables = Array.from(dialog.querySelectorAll('a[href], button:not([disabled])')).filter((el) => el.getClientRects().length > 0);
                if (!focusables.length) return;
                const first = focusables[0];
                const last = focusables[focusables.length - 1];
                const active = document.activeElement;
                if (event.shiftKey && (active === first || active === title || active === dialog)) {
                    event.preventDefault();
                    last.focus();
                } else if (!event.shiftKey && active === last) {
                    event.preventDefault();
                    first.focus();
                }
            });
            dialog.addEventListener('close', () => {
                setExpanded('false');
                lastTrigger?.focus?.({ preventScroll: true });
            });
        }

        const foot = document.getElementById('yl-foot');
        const footToggle = foot?.querySelector('[data-foot-toggle]');
        if (foot) {
            const syncFootReserve = () => {
                app.style.setProperty('--yl-foot-real', `${Math.ceil(foot.getBoundingClientRect().height)}px`);
            };
            syncFootReserve();
            if ('ResizeObserver' in window) new ResizeObserver(syncFootReserve).observe(foot);
            else window.addEventListener('resize', syncFootReserve, { passive: true });
        }
        if (foot && footToggle) {
            const footLabel = footToggle.querySelector('[data-foot-label]') || footToggle.firstChild;
            footToggle.addEventListener('click', () => {
                const open = foot.classList.toggle('is-open');
                footToggle.setAttribute('aria-expanded', open ? 'true' : 'false');
                if (footLabel) footLabel.textContent = open ? '收起链接' : '茶舍链接';
            });
            document.addEventListener('keydown', (event) => {
                if (event.key === 'Escape' && foot.classList.contains('is-open')) {
                    foot.classList.remove('is-open');
                    footToggle.setAttribute('aria-expanded', 'false');
                    if (footLabel) footLabel.textContent = '茶舍链接';
                    footToggle.focus({ preventScroll: true });
                }
            });
        }

        const hint = document.getElementById('yl-hint');
        window.__ylStartHintTimer = () => {
            if (!hint) return;
            window.clearTimeout(setupOverlay.hintTimer);
            setupOverlay.hintTimer = window.setTimeout(hideHint, 11000);
        };

        document.querySelectorAll('[data-motion-toggle]').forEach((button) => {
            button.addEventListener('click', () => setMotionOff(!motionOff));
        });
        document.documentElement.classList.toggle('yl-motion-off', motionOff);
        syncMotionButtons();
    }

    function startScene() {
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
        const hazeColor = new THREE.Color().setRGB(0.024, 0.028, 0.064);

        const camera = new THREE.PerspectiveCamera(38, 1, 0.1, 180);
        const target = new THREE.Vector3(0, 2.15, 0);
        const moonWorld = new THREE.Vector3(1.7, 3.2, -3.1);
        const moonDir = moonWorld.clone().normalize();

        const size = { w: stage.clientWidth || window.innerWidth, h: stage.clientHeight || window.innerHeight };

        /* --------------------------------------------------------------
           helpers
           -------------------------------------------------------------- */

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

        /* --------------------------------------------------------------
           environment map (procedural, no external images)
           -------------------------------------------------------------- */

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

        /* --------------------------------------------------------------
           lights
           -------------------------------------------------------------- */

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

        /* --------------------------------------------------------------
           sky + stars
           -------------------------------------------------------------- */

        const skyMaterial = new THREE.ShaderMaterial({
            side: THREE.BackSide,
            depthWrite: false,
            fog: false,
            uniforms: {
                uTime: { value: 0 },
                uMoonDir: { value: moonDir }
            },
            vertexShader: /* glsl */ `
                varying vec3 vDir;
                void main() {
                    vDir = normalize(position);
                    gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
                }
            `,
            fragmentShader: /* glsl */ `
                uniform float uTime;
                uniform vec3 uMoonDir;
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
                        p = p * 2.03 + vec2(11.3, 7.7);
                        a *= 0.5;
                    }
                    return v;
                }

                void main() {
                    vec3 d = normalize(vDir);
                    float h = clamp(d.y, -0.18, 1.0);
                    float t = uTime * 0.034;
                    vec3 horizon = vec3(0.030, 0.034, 0.078);
                    vec3 zenith = vec3(0.004, 0.006, 0.019);
                    vec3 col = mix(horizon, zenith, smoothstep(0.0, 0.64, h));
                    float detail = smoothstep(0.0, 0.16, d.y);
                    col += vec3(0.048, 0.032, 0.095) * exp(-pow((h - 0.06) * 5.4, 2.0)) * 0.36 * detail;

                    vec2 base = vec2(d.x * 2.4 + d.z * 1.1 + t * 1.7, d.y * 1.9 - t * 0.5);
                    float n = fbm(base + vec2(3.0, 1.0));
                    float n2 = fbm(vec2(d.x * 4.8 - d.z * 1.5 - t * 2.4, d.y * 3.4 + t * 0.9) + vec2(-2.0, 5.0));
                    float band = smoothstep(0.34, 0.84, n) * smoothstep(0.01, 0.55, h);
                    float breathe = 0.74 + 0.26 * sin(uTime * 0.075 + n * 5.2);
                    col += mix(vec3(0.055, 0.042, 0.125), vec3(0.018, 0.070, 0.118), n2) * band * 1.05 * breathe * detail;

                    // slow drifting cloud ribbons & faint aurora veil
                    float ribbons = fbm(vec2(base.x * 0.62 + n * 0.9, base.y * 2.2 - t * 0.7) + vec2(7.3, 2.9));
                    float veil = smoothstep(0.46, 0.80, ribbons) * smoothstep(0.04, 0.46, h) * (1.0 - smoothstep(0.64, 0.95, h));
                    col += mix(vec3(0.050, 0.056, 0.145), vec3(0.090, 0.068, 0.170), n) * veil * (0.62 + 0.24 * sin(uTime * 0.085 + ribbons * 6.0));

                    // creeping horizon haze
                    float haze = fbm(vec2(d.x * 1.6 + t * 0.9, d.z * 1.2 - t * 0.4) + vec2(1.7, 4.4));
                    col += vec3(0.050, 0.040, 0.100) * smoothstep(0.45, 0.85, haze) * (1.0 - smoothstep(0.0, 0.26, h)) * detail * 0.46;

                    float md = max(dot(d, normalize(uMoonDir)), 0.0);
                    col += vec3(0.26, 0.22, 0.52) * pow(md, 16.0) * (0.26 + 0.04 * sin(uTime * 0.33)) * detail;
                    col += vec3(0.32, 0.27, 0.46) * pow(md, 70.0) * 0.24 * detail;

                    gl_FragColor = vec4(col, 1.0);
                    #include <tonemapping_fragment>
                    #include <colorspace_fragment>
                }
            `
        });
        const sky = new THREE.Mesh(new THREE.SphereGeometry(72, 48, 24), skyMaterial);
        sky.frustumCulled = false;
        scene.add(sky);

        const starCount = lowPower ? 190 : 360;
        const starGeo = new THREE.BufferGeometry();
        const starPositions = new Float32Array(starCount * 3);
        const starSizes = new Float32Array(starCount);
        const starPhases = new Float32Array(starCount);
        const starColors = new Float32Array(starCount * 3);
        const starTints = [[0.80, 0.86, 1.0], [1.0, 0.90, 0.76], [0.76, 0.92, 1.0]];
        for (let i = 0; i < starCount; i++) {
            const a = Math.random() * Math.PI * 2;
            const y = Math.pow(Math.random(), 0.7) * 0.95 + 0.02;
            const r = Math.sqrt(Math.max(0, 1 - y * y));
            const radius = 46 + Math.random() * 18;
            starPositions[i * 3] = Math.cos(a) * r * radius;
            starPositions[i * 3 + 1] = y * radius;
            starPositions[i * 3 + 2] = Math.sin(a) * r * radius;
            starSizes[i] = 0.8 + Math.pow(Math.random(), 3) * 2.4;
            starPhases[i] = Math.random() * Math.PI * 2;
            const tint = starTints[i % starTints.length];
            const brightness = 0.55 + Math.random() * 0.45;
            starColors[i * 3] = tint[0] * brightness;
            starColors[i * 3 + 1] = tint[1] * brightness;
            starColors[i * 3 + 2] = tint[2] * brightness;
        }
        starGeo.setAttribute('position', new THREE.BufferAttribute(starPositions, 3));
        starGeo.setAttribute('aSize', new THREE.BufferAttribute(starSizes, 1));
        starGeo.setAttribute('aPhase', new THREE.BufferAttribute(starPhases, 1));
        starGeo.setAttribute('color', new THREE.BufferAttribute(starColors, 3));
        const starMaterial = new THREE.ShaderMaterial({
            transparent: true,
            depthWrite: false,
            blending: THREE.AdditiveBlending,
            vertexColors: true,
            uniforms: {
                uTime: { value: 0 },
                uPixelRatio: { value: renderer.getPixelRatio() }
            },
            vertexShader: /* glsl */ `
                attribute float aSize;
                attribute float aPhase;
                uniform float uTime;
                uniform float uPixelRatio;
                varying vec3 vColor;
                varying float vTwinkle;
                void main() {
                    vec4 mv = modelViewMatrix * vec4(position, 1.0);
                    gl_PointSize = aSize * uPixelRatio * (75.0 / max(1.0, -mv.z));
                    gl_Position = projectionMatrix * mv;
                    vColor = color;
                    vTwinkle = 0.55 + 0.45 * sin(uTime * 0.9 + aPhase);
                }
            `,
            fragmentShader: /* glsl */ `
                varying vec3 vColor;
                varying float vTwinkle;
                void main() {
                    float d = length(gl_PointCoord - vec2(0.5));
                    float core = smoothstep(0.5, 0.0, d);
                    core = pow(core, 2.2);
                    gl_FragColor = vec4(vColor * vTwinkle, core * vTwinkle);
                    #include <tonemapping_fragment>
                    #include <colorspace_fragment>
                }
            `
        });
        const starPoints = new THREE.Points(starGeo, starMaterial);
        scene.add(starPoints);

        /* --------------------------------------------------------------
           water
           -------------------------------------------------------------- */

        const ripples = Array.from({ length: 6 }, () => new THREE.Vector4(0, 0, -100, 0));
        let rippleCursor = 0;

        const waterMaterial = new THREE.ShaderMaterial({
            uniforms: {
                uTime: { value: 0 },
                uFogColor: { value: hazeColor },
                uFogDensity: { value: 0.046 },
                uMoonDir: { value: moonDir },
                uMoonPos: { value: new THREE.Vector2(moonWorld.x, moonWorld.z) },
                uRipples: { value: ripples }
            },
            vertexShader: /* glsl */ `
                varying vec3 vWorld;
                void main() {
                    vec4 world = modelMatrix * vec4(position, 1.0);
                    vWorld = world.xyz;
                    gl_Position = projectionMatrix * viewMatrix * world;
                }
            `,
            fragmentShader: /* glsl */ `
                uniform float uTime;
                uniform vec3 uFogColor;
                uniform float uFogDensity;
                uniform vec3 uMoonDir;
                uniform vec2 uMoonPos;
                uniform vec4 uRipples[6];
                varying vec3 vWorld;

                vec2 waveGrad(vec2 p, float t) {
                    vec2 g = vec2(0.0);
                    vec2 d1 = vec2(0.94, 0.34);
                    vec2 d2 = vec2(-0.46, 0.89);
                    vec2 d3 = vec2(0.62, -0.78);
                    vec2 d4 = vec2(-0.82, -0.57);
                    g += d1 * cos(dot(p, d1) * 0.72 + t * 0.62) * 0.50;
                    g += d2 * cos(dot(p, d2) * 1.24 + t * 0.83) * 0.28;
                    g += d3 * cos(dot(p, d3) * 2.10 + t * 1.10) * 0.12;
                    g += d4 * cos(dot(p, d4) * 3.10 - t * 1.34) * 0.065;
                    float r = length(p);
                    float ring = sin(r * 2.3 - t * 1.15 + sin(atan(p.y, p.x) * 5.0) * 0.4);
                    g += normalize(p + 1e-4) * ring * 0.20 * exp(-r * 0.085);
                    return g;
                }

                void main() {
                    vec2 p = vWorld.xz;
                    vec3 V = normalize(cameraPosition - vWorld);
                    float dist = length(cameraPosition - vWorld);
                    float calm = exp(-dist * dist * 0.0011);
                    vec2 grad = waveGrad(p, uTime) * calm;

                    float rippleLight = 0.0;
                    for (int i = 0; i < 6; i++) {
                        vec4 rp = uRipples[i];
                        float age = uTime - rp.z;
                        if (rp.w > 0.001 && age >= 0.0 && age < 4.8) {
                            vec2 dv = p - rp.xy;
                            float d = length(dv);
                            float front = age * 1.42;
                            float width = 0.11 + age * 0.045;
                            float env = exp(-pow((d - front) / width, 2.0));
                            env *= (1.0 - smoothstep(2.6, 4.8, age)) * rp.w;
                            rippleLight += env;
                            grad += normalize(dv + 1e-4) * env * 0.65 * sin((d - front) * 16.0);
                        }
                    }

                    vec3 N = normalize(vec3(-grad.x * 0.115, 1.0, -grad.y * 0.115));
                    vec3 R = reflect(-V, N);

                    vec3 skyRef = mix(vec3(0.040, 0.052, 0.095), vec3(0.009, 0.013, 0.030), smoothstep(0.0, 0.62, R.y));
                    vec3 moonRef = vec3(0.56, 0.50, 0.98) * pow(max(dot(R, uMoonDir), 0.0), 160.0) * 1.8
                                 + vec3(0.25, 0.23, 0.52) * pow(max(dot(R, uMoonDir), 0.0), 12.0) * 0.42;
                    vec3 warmDir = normalize(vec3(0.0, 0.44, -0.9));
                    vec3 warmRef = vec3(1.0, 0.50, 0.22) * pow(max(dot(R, warmDir), 0.0), 14.0) * 0.20;

                    float fres = pow(1.0 - max(dot(N, V), 0.0), 4.0);
                    vec3 col = mix(vec3(0.008, 0.014, 0.028), skyRef, clamp(fres * 0.75 + 0.14, 0.0, 1.0));
                    col += (moonRef + warmRef) * (0.42 + 0.58 * fres);

                    float rr = length(p);
                    col += vec3(0.16, 0.12, 0.34) * exp(-rr * 0.26) * 0.12;
                    col += vec3(0.42, 0.62, 0.72) * rippleLight * 0.55;
                    col += vec3(0.9, 0.66, 0.36) * rippleLight * exp(-rr * 0.2) * 0.22;
                    col *= mix(0.42, 1.0, smoothstep(2.8, 4.6, rr));

                    float fog = 1.0 - exp(-uFogDensity * uFogDensity * dist * dist);
                    col = mix(col, uFogColor, clamp(fog, 0.0, 1.0));

                    gl_FragColor = vec4(col, 1.0);
                    #include <tonemapping_fragment>
                    #include <colorspace_fragment>
                }
            `
        });
        const water = new THREE.Mesh(new THREE.PlaneGeometry(120, 120, 1, 1), waterMaterial);
        water.rotation.x = -Math.PI / 2;
        water.position.y = -0.55;
        scene.add(water);

        /* --------------------------------------------------------------
           materials & procedural textures
           -------------------------------------------------------------- */

        const woodTexture = makeTexture(512, 512, (ctx, S) => {
            const tones = ['#3f271c', '#382119', '#452a1e', '#341e17', '#3d251b', '#3a2219'];
            const plank = S / 6;
            for (let i = 0; i < 6; i++) {
                const x = i * plank;
                ctx.fillStyle = tones[i];
                ctx.fillRect(x, 0, plank, S);
                for (let g = 0; g < 16; g++) {
                    const gx = x + ((g + 0.5) / 16) * plank + Math.sin(g * 2.1) * 3;
                    ctx.strokeStyle = g % 3 === 0 ? 'rgba(255, 196, 140, .045)' : 'rgba(0, 0, 0, .17)';
                    ctx.lineWidth = g % 3 === 0 ? 1 : 1.2;
                    ctx.beginPath();
                    for (let y = 0; y <= S; y += 24) {
                        const wx = gx + Math.sin(y * 0.022 + g * 1.3 + i) * 4.4;
                        if (y === 0) ctx.moveTo(wx, y);
                        else ctx.lineTo(wx, y);
                    }
                    ctx.stroke();
                }
                ctx.fillStyle = 'rgba(5, 4, 5, .75)';
                ctx.fillRect(x, 0, 3, S);
                ctx.fillStyle = 'rgba(255, 205, 155, .04)';
                ctx.fillRect(x + 3, 0, 1, S);
            }
        }, { wrap: true });
        woodTexture.repeat.set(1.35, 1.35);

        const shojiTexture = makeTexture(512, 512, (ctx, S) => {
            const g = ctx.createRadialGradient(S / 2, S * 0.48, S * 0.05, S / 2, S / 2, S * 0.7);
            g.addColorStop(0, '#ffe6b9');
            g.addColorStop(0.55, '#f0c17f');
            g.addColorStop(1, '#c98547');
            ctx.fillStyle = g;
            ctx.fillRect(0, 0, S, S);
            for (let i = 0; i < 90; i++) {
                ctx.fillStyle = i % 2 ? 'rgba(255, 244, 214, .05)' : 'rgba(110, 60, 24, .045)';
                ctx.fillRect(Math.random() * S, Math.random() * S, 20 + Math.random() * 70, 1 + Math.random() * 2);
            }
            ctx.strokeStyle = '#2b160d';
            ctx.lineCap = 'butt';
            for (const p of [0.25, 0.5, 0.75]) {
                ctx.lineWidth = 8;
                ctx.beginPath();
                ctx.moveTo(S * p, 0);
                ctx.lineTo(S * p, S);
                ctx.moveTo(0, S * p);
                ctx.lineTo(S, S * p);
                ctx.stroke();
            }
            ctx.lineWidth = 22;
            ctx.strokeRect(0, 0, S, S);
            ctx.strokeStyle = 'rgba(255, 212, 152, .18)';
            ctx.lineWidth = 2;
            for (const p of [0.25, 0.5, 0.75]) {
                ctx.beginPath();
                ctx.moveTo(S * p + 6, 0);
                ctx.lineTo(S * p + 6, S);
                ctx.moveTo(0, S * p + 6);
                ctx.lineTo(S, S * p + 6);
                ctx.stroke();
            }
        });

        const roofTexture = makeTexture(512, 512, (ctx, S) => {
            ctx.fillStyle = '#111623';
            ctx.fillRect(0, 0, S, S);
            const row = 26;
            for (let y = 0; y < S + row; y += row) {
                const shade = ctx.createLinearGradient(0, y, 0, y + row);
                shade.addColorStop(0, 'rgba(88, 100, 140, .20)');
                shade.addColorStop(0.28, 'rgba(34, 42, 68, .14)');
                shade.addColorStop(0.86, 'rgba(4, 6, 12, .35)');
                shade.addColorStop(1, 'rgba(0, 0, 0, .62)');
                ctx.fillStyle = shade;
                ctx.fillRect(0, y, S, row);
                ctx.fillStyle = 'rgba(0, 0, 0, .48)';
                ctx.fillRect(0, y + row - 2, S, 3);
                const offset = (Math.round(y / row) % 2) * 28;
                ctx.fillStyle = 'rgba(0, 0, 0, .28)';
                for (let x = offset; x < S; x += 56) ctx.fillRect(x, y, 2, row);
            }
            for (let i = 0; i < 160; i++) {
                ctx.fillStyle = Math.random() > 0.5 ? 'rgba(190, 200, 240, .04)' : 'rgba(0, 0, 0, .08)';
                ctx.fillRect(Math.random() * S, Math.random() * S, 2 + Math.random() * 8, 1 + Math.random() * 2);
            }
        }, { wrap: true });
        roofTexture.repeat.set(2.6, 2.6);

        const deckTop = new THREE.MeshStandardMaterial({ map: woodTexture, color: 0xffffff, roughness: 0.56, metalness: 0.06, envMapIntensity: 0.75 });
        const deckSide = new THREE.MeshStandardMaterial({ color: 0x1a100c, roughness: 0.72, metalness: 0.05 });
        const stoneMaterial = new THREE.MeshStandardMaterial({ color: 0x1a2030, roughness: 0.84, metalness: 0.08, envMapIntensity: 0.4 });
        const stoneDark = new THREE.MeshStandardMaterial({ color: 0x141926, roughness: 0.86, metalness: 0.06 });
        const woodDark = new THREE.MeshStandardMaterial({ color: 0x2c1710, roughness: 0.52, metalness: 0.08, envMapIntensity: 0.55 });
        const woodWarm = new THREE.MeshStandardMaterial({ color: 0x4b2918, roughness: 0.5, metalness: 0.06, envMapIntensity: 0.55 });
        const bronze = new THREE.MeshStandardMaterial({ color: 0xc19156, roughness: 0.3, metalness: 0.72, envMapIntensity: 1.15, emissive: 0x3a220a, emissiveIntensity: 0.3 });
        const roofMaterial = new THREE.MeshStandardMaterial({ map: roofTexture, color: 0xf2f4ff, roughness: 0.36, metalness: 0.38, envMapIntensity: 1.35 });

        /* --------------------------------------------------------------
           island, deck, railing
           -------------------------------------------------------------- */

        const root = new THREE.Group();
        scene.add(root);

        const rimBase = new THREE.Mesh(new THREE.CylinderGeometry(3.66, 3.8, 0.96, 80, 1, false), stoneMaterial);
        rimBase.position.y = -0.14;
        rimBase.receiveShadow = true;
        root.add(rimBase);

        const rimInset = new THREE.Mesh(new THREE.TorusGeometry(3.48, 0.012, 6, 120), new THREE.MeshBasicMaterial({ color: 0x5b4a3a, transparent: true, opacity: 0.5 }));
        rimInset.rotation.x = Math.PI / 2;
        rimInset.position.y = 0.345;
        root.add(rimInset);

        const deck = new THREE.Mesh(new THREE.CylinderGeometry(3.28, 3.28, 0.16, 80, 1, false), [deckSide, deckTop, stoneDark]);
        deck.position.y = 0.34;
        deck.receiveShadow = true;
        root.add(deck);

        const deckTrim = new THREE.Mesh(new THREE.TorusGeometry(3.285, 0.02, 8, 140), bronze);
        deckTrim.rotation.x = Math.PI / 2;
        deckTrim.position.y = 0.424;
        root.add(deckTrim);

        // low railing around the back half of the deck
        const railMat = new THREE.MeshStandardMaterial({ color: 0x261610, roughness: 0.58, metalness: 0.06 });
        const railRadius = 3.02;
        const railStart = 1.0;
        const railEnd = Math.PI * 2 - 1.0;
        const railPosts = 11;
        for (let i = 0; i < railPosts; i++) {
            const a = railStart + (railEnd - railStart) * (i / (railPosts - 1));
            const post = new THREE.Mesh(new THREE.CylinderGeometry(0.032, 0.04, 0.92, 8), railMat);
            post.position.set(Math.sin(a) * railRadius, 0.42 + 0.46, Math.cos(a) * railRadius);
            post.castShadow = !lowPower;
            root.add(post);
            const cap = new THREE.Mesh(new THREE.SphereGeometry(0.048, 10, 8), bronze);
            cap.position.set(post.position.x, 0.42 + 0.95, post.position.z);
            root.add(cap);
        }
        for (const [height, radius] of [[0.42 + 0.88, 0.026], [0.42 + 0.5, 0.016]]) {
            const pts = [];
            for (let i = 0; i <= 28; i++) {
                const a = railStart + (railEnd - railStart) * (i / 28);
                pts.push(new THREE.Vector3(Math.sin(a) * railRadius, height, Math.cos(a) * railRadius));
            }
            const rail = new THREE.Mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts), 90, radius, 6, false), railMat);
            rail.castShadow = !lowPower;
            root.add(rail);
        }

        /* --------------------------------------------------------------
           pavilion
           -------------------------------------------------------------- */

        const pavilion = new THREE.Group();
        pavilion.position.y = 0.42;
        root.add(pavilion);

        const pickables = [];
        const markPick = (mesh, type) => {
            mesh.userData.pick = type;
            pickables.push(mesh);
            return mesh;
        };

        const podium = new THREE.Mesh(new THREE.CylinderGeometry(1.86, 1.94, 0.16, 8), stoneDark);
        podium.position.y = 0.08;
        podium.rotation.y = Math.PI / 8;
        podium.receiveShadow = true;
        podium.castShadow = !lowPower;
        pavilion.add(podium);
        markPick(podium, 'pavilion');

        for (const [w, d, h, y, z] of [[1.1, 0.34, 0.08, 0.04, 1.98], [1.42, 0.3, 0.07, 0.12, 2.12]]) {
            const step = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), stoneMaterial);
            step.position.set(0, y, z);
            step.receiveShadow = true;
            pavilion.add(step);
        }

        const columns = [];
        for (const sx of [-1, 1]) {
            for (const sz of [-1, 1]) {
                const col = new THREE.Mesh(new THREE.CylinderGeometry(0.068, 0.078, 2.36, 12), woodDark);
                col.position.set(sx * 1.12, 1.34, sz * 1.12);
                col.castShadow = !lowPower;
                pavilion.add(col);
                markPick(col, 'pavilion');
                columns.push(col);

                const base = new THREE.Mesh(new THREE.CylinderGeometry(0.11, 0.13, 0.09, 12), stoneMaterial);
                base.position.set(sx * 1.12, 0.21, sz * 1.12);
                pavilion.add(base);

                const capital = new THREE.Mesh(new THREE.BoxGeometry(0.23, 0.085, 0.23), woodWarm);
                capital.position.set(sx * 1.12, 2.5, sz * 1.12);
                pavilion.add(capital);

                const collar = new THREE.Mesh(new THREE.TorusGeometry(0.078, 0.013, 6, 16), bronze);
                collar.rotation.x = Math.PI / 2;
                collar.position.set(sx * 1.12, 2.36, sz * 1.12);
                pavilion.add(collar);
            }
        }

        for (const sz of [-1, 1]) {
            const beam = new THREE.Mesh(new THREE.BoxGeometry(2.52, 0.15, 0.13), woodDark);
            beam.position.set(0, 2.53, sz * 1.12);
            beam.castShadow = !lowPower;
            pavilion.add(beam);
        }
        for (const sx of [-1, 1]) {
            const beam = new THREE.Mesh(new THREE.BoxGeometry(0.13, 0.15, 2.52), woodDark);
            beam.position.set(sx * 1.12, 2.53, 0);
            beam.castShadow = !lowPower;
            pavilion.add(beam);
        }

        const shojiMaterial = new THREE.MeshStandardMaterial({
            map: shojiTexture,
            emissive: 0xffad66,
            emissiveMap: shojiTexture,
            emissiveIntensity: 1.05,
            roughness: 0.9,
            metalness: 0,
            side: THREE.DoubleSide
        });

        const backWall = new THREE.Mesh(new THREE.PlaneGeometry(2.05, 1.96), shojiMaterial);
        backWall.position.set(0, 1.24, -1.06);
        pavilion.add(backWall);
        markPick(backWall, 'pavilion');

        for (const sx of [-1, 1]) {
            const sideWall = new THREE.Mesh(new THREE.PlaneGeometry(2.0, 1.96), shojiMaterial);
            sideWall.position.set(sx * 1.06, 1.24, 0);
            sideWall.rotation.y = sx * Math.PI / 2;
            pavilion.add(sideWall);
            markPick(sideWall, 'pavilion');
        }

        const warmGlow = addGlow(pavilion, 0xff9a4d, 3.6, 0.2, 0, 1.25, -0.4);
        warmGlow.material.blending = THREE.AdditiveBlending;

        const interiorLight = new THREE.PointLight(0xff9b52, lowPower ? 9 : 12, 7.5, 2);
        interiorLight.position.set(0, 1.45, 0.25);
        pavilion.add(interiorLight);

        const porchLight = new THREE.PointLight(0xffac6a, lowPower ? 3.2 : 4.6, 6.2, 2);
        porchLight.position.set(0, 1.05, 1.9);
        pavilion.add(porchLight);

        // furniture
        const lacquer = new THREE.MeshStandardMaterial({ color: 0x2a150e, roughness: 0.38, metalness: 0.12, envMapIntensity: 0.8 });
        const table = new THREE.Mesh(new THREE.BoxGeometry(0.96, 0.065, 0.58), lacquer);
        table.position.set(0, 0.555, 0.06);
        table.castShadow = !lowPower;
        pavilion.add(table);
        markPick(table, 'pavilion');
        for (const [lx, lz] of [[-0.38, -0.18], [0.38, -0.18], [-0.38, 0.3], [0.38, 0.3]]) {
            const leg = new THREE.Mesh(new THREE.BoxGeometry(0.055, 0.33, 0.055), woodDark);
            leg.position.set(lx, 0.35, lz + 0.06);
            pavilion.add(leg);
        }
        const tray = new THREE.Mesh(new THREE.BoxGeometry(0.7, 0.016, 0.4), woodWarm);
        tray.position.set(0, 0.596, 0.05);
        pavilion.add(tray);

        const teapotMat = new THREE.MeshStandardMaterial({ color: 0x5b3a2c, roughness: 0.3, metalness: 0.34, envMapIntensity: 0.9 });
        const teapot = new THREE.Group();
        teapot.position.set(0.02, 0.665, 0.03);
        const pot = new THREE.Mesh(new THREE.SphereGeometry(0.125, 20, 14), teapotMat);
        pot.scale.y = 0.82;
        pot.castShadow = !lowPower;
        teapot.add(pot);
        const lid = new THREE.Mesh(new THREE.CylinderGeometry(0.06, 0.075, 0.022, 16), teapotMat);
        lid.position.y = 0.105;
        teapot.add(lid);
        const knob = new THREE.Mesh(new THREE.SphereGeometry(0.022, 10, 8), teapotMat);
        knob.position.y = 0.132;
        teapot.add(knob);
        const spout = new THREE.Mesh(new THREE.CylinderGeometry(0.016, 0.032, 0.17, 10), teapotMat);
        spout.position.set(-0.14, 0.035, 0);
        spout.rotation.z = 0.95;
        teapot.add(spout);
        const handle = new THREE.Mesh(new THREE.TorusGeometry(0.075, 0.017, 8, 20, Math.PI * 1.25), teapotMat);
        handle.position.set(0.125, 0.02, 0);
        handle.rotation.z = -0.55;
        teapot.add(handle);
        pavilion.add(teapot);

        const celadon = new THREE.MeshStandardMaterial({ color: 0x9bb9a7, roughness: 0.28, metalness: 0.1, envMapIntensity: 0.9 });
        for (const [cx, cz] of [[-0.28, 0.1], [0.3, 0.08]]) {
            const cup = new THREE.Mesh(new THREE.CylinderGeometry(0.052, 0.036, 0.068, 16), celadon);
            cup.position.set(cx, 0.64, cz);
            cup.castShadow = !lowPower;
            pavilion.add(cup);
        }

        const cushionMat = new THREE.MeshStandardMaterial({ color: 0x6b2d24, roughness: 0.92 });
        for (const [cx, cz, ry] of [[-0.6, 0.12, 0.4], [0.62, 0.05, -0.3]]) {
            const cushion = new THREE.Mesh(new THREE.CylinderGeometry(0.22, 0.23, 0.075, 24), cushionMat);
            cushion.position.set(cx, 0.205, cz);
            cushion.scale.z = 0.82;
            cushion.rotation.y = ry;
            pavilion.add(cushion);
        }

        // steam puffs above the teapot
        const steamSprites = [];
        for (let i = 0; i < 4; i++) {
            const material = new THREE.SpriteMaterial({
                map: dotTexture,
                color: 0xffe3c4,
                transparent: true,
                opacity: 0.1,
                depthWrite: false
            });
            const sprite = new THREE.Sprite(material);
            sprite.position.set(0.02 + (i - 1.5) * 0.07, 0.84 + i * 0.15, 0.03);
            sprite.scale.set(0.22 + i * 0.06, 0.22 + i * 0.06, 1);
            sprite.userData = { phase: i * 1.7, baseX: 0.02 + (i - 1.5) * 0.06, baseY: 0.82 + i * 0.13 };
            pavilion.add(sprite);
            steamSprites.push(sprite);
        }

        // curved roof
        function buildRoofGeometry() {
            const N = 42;
            const half = 2.44;
            const apex = 1.1;
            const thick = 0.13;
            const up = 0.3;
            const positions = [];
            const uvs = [];
            const indices = [];

            const P = (u, v, dy) => {
                const au = Math.abs(u);
                const av = Math.abs(v);
                const corner = Math.pow(au * av, 3);
                const flare = 1 + 0.085 * corner;
                return [
                    u * half * flare,
                    apex * Math.pow(Math.max(0, 1 - Math.max(au, av)), 1.55) + up * corner + dy,
                    v * half * flare
                ];
            };

            for (let pass = 0; pass < 2; pass++) {
                const offset = pass === 0 ? 0 : -thick;
                const start = positions.length / 3;
                for (let j = 0; j <= N; j++) {
                    for (let i = 0; i <= N; i++) {
                        const u = i / N * 2 - 1;
                        const v = j / N * 2 - 1;
                        const p = P(u, v, offset);
                        positions.push(p[0], p[1], p[2]);
                        uvs.push(i / N, j / N);
                    }
                }
                const row = N + 1;
                for (let j = 0; j < N; j++) {
                    for (let i = 0; i < N; i++) {
                        const a = start + j * row + i;
                        const b = a + 1;
                        const c = a + row;
                        const d = c + 1;
                        if (pass === 0) indices.push(a, c, b, b, c, d);
                        else indices.push(a, b, c, b, d, c);
                    }
                }
            }

            const geo = new THREE.BufferGeometry();
            geo.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
            geo.setAttribute('uv', new THREE.Float32BufferAttribute(uvs, 2));
            geo.setIndex(indices);
            geo.computeVertexNormals();
            return { geo, P };
        }

        const roofBaseY = 2.5;
        const { geo: roofGeo, P: roofPoint } = buildRoofGeometry();
        const roof = new THREE.Mesh(roofGeo, roofMaterial);
        roof.position.y = roofBaseY;
        roof.castShadow = !lowPower;
        roof.receiveShadow = !lowPower;
        pavilion.add(roof);
        markPick(roof, 'pavilion');

        // golden eave rim
        const eavePoints = [];
        const pushEdge = (fn, skipFirst) => {
            for (let i = skipFirst ? 1 : 0; i <= 22; i++) {
                const s = i / 22;
                const p = roofPoint(...fn(s), -0.065);
                eavePoints.push(new THREE.Vector3(p[0], p[1] + roofBaseY, p[2]));
            }
        };
        pushEdge((s) => [1, s * 2 - 1], false);
        pushEdge((s) => [1 - s * 2, 1], true);
        pushEdge((s) => [-1, 1 - s * 2], true);
        pushEdge((s) => [-1 + s * 2, -1], true);
        const eaveCurve = new THREE.CatmullRomCurve3(eavePoints, true, 'centripetal');
        const eaveRim = new THREE.Mesh(new THREE.TubeGeometry(eaveCurve, 240, 0.058, 6, true), bronze);
        pavilion.add(eaveRim);

        // roof ridges from apex to corners
        for (const sx of [-1, 1]) {
            for (const sz of [-1, 1]) {
                const pts = [];
                for (let i = 0; i <= 18; i++) {
                    const s = 0.03 + (i / 18) * 0.97;
                    const p = roofPoint(sx * s, sz * s, 0.028);
                    pts.push(new THREE.Vector3(p[0], p[1] + roofBaseY, p[2]));
                }
                const ridge = new THREE.Mesh(new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts), 34, 0.032, 6, false), bronze);
                pavilion.add(ridge);
            }
        }

        const finialBase = new THREE.Mesh(new THREE.CylinderGeometry(0.075, 0.13, 0.12, 12), bronze);
        finialBase.position.y = roofBaseY + 1.1;
        pavilion.add(finialBase);
        const finialBall = new THREE.Mesh(new THREE.SphereGeometry(0.085, 14, 10), bronze);
        finialBall.position.y = roofBaseY + 1.2;
        pavilion.add(finialBall);
        const finialTip = new THREE.Mesh(new THREE.ConeGeometry(0.04, 0.18, 10), bronze);
        finialTip.position.y = roofBaseY + 1.34;
        pavilion.add(finialTip);

        /* --------------------------------------------------------------
           hanging lanterns
           -------------------------------------------------------------- */

        const lanterns = [];
        const lanternBodyMaterial = new THREE.MeshStandardMaterial({
            color: 0xffb45f,
            emissive: 0xff7a26,
            emissiveIntensity: 2.2,
            roughness: 0.82,
            metalness: 0
        });

        function makeLantern(x, y, z, cord, phase) {
            const pivot = new THREE.Group();
            pivot.position.set(x, y, z);
            pavilion.add(pivot);

            const cordMesh = new THREE.Mesh(new THREE.CylinderGeometry(0.008, 0.008, cord, 6), woodDark);
            cordMesh.position.y = -cord / 2;
            pivot.add(cordMesh);

            const bodyY = -cord - 0.23;
            const capTop = new THREE.Mesh(new THREE.CylinderGeometry(0.09, 0.115, 0.055, 16), woodWarm);
            capTop.position.y = bodyY + 0.215;
            pivot.add(capTop);
            const body = new THREE.Mesh(new THREE.SphereGeometry(0.2, 20, 14), lanternBodyMaterial);
            body.scale.set(1, 1.18, 1);
            body.position.y = bodyY;
            pivot.add(body);
            const capBottom = new THREE.Mesh(new THREE.CylinderGeometry(0.1, 0.08, 0.05, 16), woodWarm);
            capBottom.position.y = bodyY - 0.225;
            pivot.add(capBottom);
            const tassel = new THREE.Mesh(new THREE.CylinderGeometry(0.014, 0.022, 0.26, 8), new THREE.MeshStandardMaterial({ color: 0xa64a2c, roughness: 0.75 }));
            tassel.position.y = bodyY - 0.38;
            pivot.add(tassel);

            const glow = addGlow(pivot, 0xff9848, 1.75, 0.5, 0, bodyY, 0.04);
            const light = new THREE.PointLight(0xff8c44, lowPower ? 2.8 : 3.6, 4.8, 2);
            light.position.set(0, bodyY, 0.05);
            pivot.add(light);
            lanterns.push({ pivot, bodyY, phase, glow, light });
        }

        makeLantern(-1.52, 2.7, 1.05, 0.34, 0.2);
        makeLantern(1.52, 2.7, 1.05, 0.34, 1.5);

        /* --------------------------------------------------------------
           deck details: stone lantern + rocks
           -------------------------------------------------------------- */

        const stoneLamp = new THREE.Group();
        stoneLamp.position.set(2.28, 0.42, 1.18);
        const sBase = new THREE.Mesh(new THREE.CylinderGeometry(0.16, 0.2, 0.09, 8), stoneMaterial);
        sBase.position.y = 0.045;
        stoneLamp.add(sBase);
        const sStem = new THREE.Mesh(new THREE.CylinderGeometry(0.065, 0.085, 0.44, 8), stoneMaterial);
        sStem.position.y = 0.3;
        stoneLamp.add(sStem);
        const sShelf = new THREE.Mesh(new THREE.CylinderGeometry(0.22, 0.17, 0.055, 8), stoneMaterial);
        sShelf.position.y = 0.54;
        stoneLamp.add(sShelf);
        const lampPaper = new THREE.Mesh(new THREE.BoxGeometry(0.2, 0.21, 0.2), new THREE.MeshStandardMaterial({ color: 0xffc375, emissive: 0xff8a3c, emissiveIntensity: 1.8, roughness: 0.9 }));
        lampPaper.position.y = 0.68;
        stoneLamp.add(lampPaper);
        const lampRoof = new THREE.Mesh(new THREE.ConeGeometry(0.29, 0.18, 4), stoneMaterial);
        lampRoof.position.y = 0.88;
        lampRoof.rotation.y = Math.PI / 4;
        stoneLamp.add(lampRoof);
        addGlow(stoneLamp, 0xffa55a, 0.95, 0.4, 0, 0.68, 0.02);
        root.add(stoneLamp);

        const rockMat = new THREE.MeshStandardMaterial({ color: 0x1c2232, roughness: 0.92, metalness: 0.04, flatShading: true });
        const rockGroup = new THREE.Group();
        rockGroup.position.set(-2.38, 0.42, 1.02);
        const rockSpecs = [
            [0, 0.25, 0, 0.4, 0.52, 0.36],
            [0.34, 0.16, 0.1, 0.24, 0.3, 0.24],
            [-0.3, 0.12, 0.06, 0.2, 0.24, 0.22]
        ];
        for (const [x, y, z, sx, sy, sz] of rockSpecs) {
            const rock = new THREE.Mesh(new THREE.DodecahedronGeometry(0.5, 0), rockMat);
            rock.position.set(x, y, z);
            rock.scale.set(sx, sy, sz);
            rock.rotation.set(x * 2.1, y * 3.2, z * 1.6);
            rock.castShadow = !lowPower;
            rockGroup.add(rock);
        }
        const mossMat = new THREE.MeshStandardMaterial({ color: 0x2a4332, roughness: 0.95 });
        const moss = new THREE.Mesh(new THREE.SphereGeometry(0.32, 14, 10), mossMat);
        moss.scale.set(1.05, 0.3, 0.85);
        moss.position.set(0.05, 0.5, -0.02);
        rockGroup.add(moss);
        root.add(rockGroup);

        /* --------------------------------------------------------------
           vinyl moon
           -------------------------------------------------------------- */

        function drawRecord(ctx, S) {
            const c = S / 2;
            const R = S * 0.492;
            ctx.clearRect(0, 0, S, S);
            ctx.save();
            ctx.beginPath();
            ctx.arc(c, c, R, 0, Math.PI * 2);
            ctx.clip();

            const base = ctx.createRadialGradient(c - R * 0.26, c - R * 0.3, R * 0.04, c, c, R);
            base.addColorStop(0, '#3a3d72');
            base.addColorStop(0.3, '#1d1f42');
            base.addColorStop(0.68, '#101227');
            base.addColorStop(1, '#070812');
            ctx.fillStyle = base;
            ctx.fillRect(0, 0, S, S);

            // lunar-style mottling inside the grooves
            const mottles = ['rgba(126,123,220,.07)', 'rgba(86,140,200,.05)', 'rgba(240,196,140,.05)'];
            for (let i = 0; i < 30; i++) {
                const a = Math.random() * Math.PI * 2;
                const r = R * (0.2 + Math.random() * 0.72);
                const size = R * (0.06 + Math.random() * 0.16);
                const g = ctx.createRadialGradient(c + Math.cos(a) * r, c + Math.sin(a) * r, 0, c + Math.cos(a) * r, c + Math.sin(a) * r, size);
                g.addColorStop(0, mottles[i % 3]);
                g.addColorStop(1, 'rgba(0,0,0,0)');
                ctx.fillStyle = g;
                ctx.fillRect(0, 0, S, S);
            }

            // fine grooves
            for (let r = S * 0.158; r < R * 0.985; r += S * 0.0042) {
                const alpha = 0.03 + 0.045 * (0.5 + 0.5 * Math.sin(r * 1.73));
                ctx.strokeStyle = Math.round(r) % 3 === 0 ? `rgba(178,172,255,${alpha})` : `rgba(214,206,255,${alpha * 0.8})`;
                ctx.lineWidth = 0.8 + (Math.sin(r * 0.37) + 1) * 0.32;
                ctx.beginPath();
                ctx.arc(c, c, r, 0, Math.PI * 2);
                ctx.stroke();
            }

            // bright groove reflections
            const arcs = [
                [S * 0.32, -0.85, 1.55, '170,195,255', 0.4, 2.0],
                [S * 0.405, -0.7, 1.25, '255,205,160', 0.32, 1.6],
                [S * 0.24, 2.2, 1.25, '185,170,255', 0.36, 1.4],
                [S * 0.445, 2.45, 0.8, '130,220,255', 0.28, 1.8]
            ];
            for (const [rad, start, span, rgb, alpha, lw] of arcs) {
                const grd = ctx.createLinearGradient(c + Math.cos(start) * rad, c + Math.sin(start) * rad, c + Math.cos(start + span) * rad, c + Math.sin(start + span) * rad);
                grd.addColorStop(0, `rgba(${rgb},0)`);
                grd.addColorStop(0.5, `rgba(${rgb},${alpha})`);
                grd.addColorStop(1, `rgba(${rgb},0)`);
                ctx.strokeStyle = grd;
                ctx.lineWidth = lw;
                ctx.lineCap = 'round';
                ctx.beginPath();
                ctx.arc(c, c, rad, start, start + span);
                ctx.stroke();
            }

            // glossy sweep
            ctx.globalCompositeOperation = 'lighter';
            const sheen = ctx.createLinearGradient(0, 0, S, S);
            sheen.addColorStop(0, 'rgba(120,135,255,0)');
            sheen.addColorStop(0.3, 'rgba(146,158,255,.12)');
            sheen.addColorStop(0.45, 'rgba(255,255,255,.15)');
            sheen.addColorStop(0.52, 'rgba(150,160,255,.04)');
            sheen.addColorStop(0.7, 'rgba(255,172,112,.1)');
            sheen.addColorStop(1, 'rgba(255,170,110,0)');
            ctx.fillStyle = sheen;
            ctx.fillRect(0, 0, S, S);
            ctx.globalCompositeOperation = 'source-over';

            ctx.strokeStyle = 'rgba(238,216,182,.55)';
            ctx.lineWidth = 5;
            ctx.beginPath();
            ctx.arc(c, c, R - 4, 0, Math.PI * 2);
            ctx.stroke();

            // center label
            const lr = S * 0.156;
            ctx.save();
            ctx.beginPath();
            ctx.arc(c, c, lr, 0, Math.PI * 2);
            ctx.clip();
            const lg = ctx.createRadialGradient(c - lr * 0.3, c - lr * 0.35, lr * 0.06, c, c, lr);
            lg.addColorStop(0, '#fae4ba');
            lg.addColorStop(0.52, '#d9a968');
            lg.addColorStop(1, '#895839');
            ctx.fillStyle = lg;
            ctx.fillRect(c - lr, c - lr, lr * 2, lr * 2);
            ctx.strokeStyle = 'rgba(58,33,22,.32)';
            ctx.lineWidth = 2;
            for (const rr of [lr * 0.93, lr * 0.88, lr * 0.64]) {
                ctx.beginPath();
                ctx.arc(c, c, rr, 0, Math.PI * 2);
                ctx.stroke();
            }
            // single-character tea seal
            ctx.fillStyle = 'rgba(45,26,21,.86)';
            ctx.font = `700 ${Math.round(lr * 0.62)}px "Noto Serif SC", "Songti SC", "STSong", "SimSun", serif`;
            ctx.textAlign = 'center';
            ctx.textBaseline = 'middle';
            ctx.fillText('茶', c, c + lr * 0.015);
            ctx.restore();

            ctx.strokeStyle = 'rgba(20,12,14,.78)';
            ctx.lineWidth = 7;
            ctx.beginPath();
            ctx.arc(c, c, lr, 0, Math.PI * 2);
            ctx.stroke();

            ctx.fillStyle = '#05060c';
            ctx.beginPath();
            ctx.arc(c, c, S * 0.008, 0, Math.PI * 2);
            ctx.fill();
            ctx.strokeStyle = 'rgba(244,214,166,.55)';
            ctx.lineWidth = 3;
            ctx.beginPath();
            ctx.arc(c, c, S * 0.011, 0, Math.PI * 2);
            ctx.stroke();
            ctx.restore();
        }

        const recordTexture = makeTexture(1024, 1024, drawRecord);
        const recordMaterial = new THREE.MeshStandardMaterial({
            map: recordTexture,
            roughness: 0.38,
            metalness: 0.28,
            emissive: 0xffffff,
            emissiveMap: recordTexture,
            emissiveIntensity: 0.62,
            envMapIntensity: 0.9
        });

        const moonGroup = new THREE.Group();
        moonGroup.position.copy(moonWorld);
        moonGroup.rotation.set(-0.06, -0.24, 0.11);
        root.add(moonGroup);

        const haloViolet = addGlow(moonGroup, 0x7668ff, 8.4, 0.48, 0, 0, -0.14);
        const haloAmber = addGlow(moonGroup, 0xf2c58d, 4.9, 0.22, 0, 0, -0.1);

        const recordMesh = new THREE.Mesh(new THREE.CircleGeometry(2.08, 96), recordMaterial);
        moonGroup.add(recordMesh);
        markPick(recordMesh, 'moon');

        const moonRim = new THREE.Mesh(new THREE.TorusGeometry(2.088, 0.024, 8, 180), bronze);
        moonGroup.add(moonRim);

        const orbitRing = new THREE.Mesh(
            new THREE.TorusGeometry(2.52, 0.0075, 6, 180),
            new THREE.MeshBasicMaterial({ color: 0x8fd6ea, transparent: true, opacity: 0.32, blending: THREE.AdditiveBlending, depthWrite: false })
        );
        orbitRing.rotation.set(0.34, 0.26, 0.12);
        moonGroup.add(orbitRing);

        const soundRings = [];
        for (let i = 0; i < 3; i++) {
            const material = new THREE.MeshBasicMaterial({
                color: i === 1 ? 0xa99cff : 0x8fdcff,
                transparent: true,
                opacity: 0,
                blending: THREE.AdditiveBlending,
                depthWrite: false,
                side: THREE.DoubleSide
            });
            const mesh = new THREE.Mesh(new THREE.RingGeometry(0.988, 1, 128), material);
            mesh.position.z = 0.055;
            mesh.visible = false;
            moonGroup.add(mesh);
            soundRings.push({ mesh, material, age: 99 });
        }

        /* --------------------------------------------------------------
           floating lanterns & fireflies
           -------------------------------------------------------------- */

        const floaters = [];
        const floaterCount = lowPower ? 4 : 6;
        const floaterGlowMat = new THREE.MeshBasicMaterial({ color: 0xffc47b, toneMapped: false });
        const floaterBaseMat = new THREE.MeshStandardMaterial({ color: 0x251913, roughness: 0.7 });
        for (let i = 0; i < floaterCount; i++) {
            const group = new THREE.Group();
            const base = new THREE.Mesh(new THREE.CylinderGeometry(0.19, 0.23, 0.055, 12, 1, false), floaterBaseMat);
            group.add(base);
            const flame = new THREE.Mesh(new THREE.SphereGeometry(0.095, 12, 10), floaterGlowMat);
            flame.position.y = 0.08;
            flame.scale.y = 1.2;
            group.add(flame);
            addGlow(group, 0xffa152, 1.15, 0.5, 0, 0.1, 0.02);
            group.userData = {
                angle: (i / floaterCount) * Math.PI * 2 + 0.4,
                radius: 4.5 + (i % 3) * 0.62 + (i % 2) * 0.2,
                speed: 0.011 + (i % 2) * 0.004,
                phase: i * 1.31
            };
            group.position.y = -0.46;
            scene.add(group);
            floaters.push(group);
        }

        const fireflyCount = lowPower ? 26 : 44;
        const fireflyGeo = new THREE.BufferGeometry();
        const fPositions = new Float32Array(fireflyCount * 3);
        const fBase = [];
        const fColors = new Float32Array(fireflyCount * 3);
        const fTints = [[1.0, 0.72, 0.38], [0.55, 0.86, 1.0], [1.0, 0.86, 0.62]];
        for (let i = 0; i < fireflyCount; i++) {
            const a = Math.random() * Math.PI * 2;
            const r = 1.2 + Math.pow(Math.random(), 0.75) * 4.6;
            const y = 0.55 + Math.random() * 3.6;
            fBase.push({ x: Math.cos(a) * r, y, z: Math.sin(a) * r, phase: Math.random() * Math.PI * 2, amp: 0.16 + Math.random() * 0.28, speed: 0.25 + Math.random() * 0.4 });
            fPositions[i * 3] = fBase[i].x;
            fPositions[i * 3 + 1] = fBase[i].y;
            fPositions[i * 3 + 2] = fBase[i].z;
            const tint = fTints[i % fTints.length];
            fColors[i * 3] = tint[0];
            fColors[i * 3 + 1] = tint[1];
            fColors[i * 3 + 2] = tint[2];
        }
        fireflyGeo.setAttribute('position', new THREE.BufferAttribute(fPositions, 3));
        fireflyGeo.setAttribute('color', new THREE.BufferAttribute(fColors, 3));
        const fireflyMaterial = new THREE.PointsMaterial({
            map: dotTexture,
            size: 0.14,
            sizeAttenuation: true,
            transparent: true,
            opacity: 0.8,
            vertexColors: true,
            blending: THREE.AdditiveBlending,
            depthWrite: false,
            fog: false
        });
        const fireflies = new THREE.Points(fireflyGeo, fireflyMaterial);
        scene.add(fireflies);

        /* --------------------------------------------------------------
           flanking bamboo grove & drifting leaves
           -------------------------------------------------------------- */

        const bambooGrove = new THREE.Group();
        const bambooStalks = [];
        const bambooMat = new THREE.MeshStandardMaterial({
            color: 0x2a5043,
            roughness: 0.8,
            metalness: 0.04,
            emissive: 0x143d30,
            emissiveIntensity: 0.58,
            envMapIntensity: 0.4
        });
        const bambooLeafMat = new THREE.MeshBasicMaterial({
            color: 0x3f7059,
            transparent: true,
            opacity: 0.84,
            side: THREE.DoubleSide,
            depthWrite: false,
            fog: true
        });
        const bambooLeafGeo = new THREE.PlaneGeometry(0.52, 0.13);
        const bambooSpecs = [
            [-6.9, -2.6, 7.8, -0.05, 0.4],
            [-5.7, -1.15, 6.3, 0.05, 1.3],
            [-7.7, 0.25, 7.1, -0.045, 2.2],
            [-6.1, 1.55, 5.5, 0.055, 3.1],
            [-8.5, -1.5, 8.2, 0.02, 4.3],
            [-5.0, 0.55, 5.2, 0.065, 1.7],
            [-7.3, 1.85, 8.6, -0.035, 0.7],
            [-9.2, -0.45, 9.4, 0.03, 5.2],
            [-4.35, 2.75, 4.4, 0.075, 0.2],
            [5.45, -2.45, 7.5, 0.05, 0.9],
            [4.65, -1.05, 6.1, -0.05, 2.0],
            [6.25, 0.35, 6.9, 0.045, 3.5],
            [4.95, 1.6, 5.4, -0.055, 4.7],
            [6.95, -1.35, 8.0, -0.02, 5.6],
            [5.1, -0.1, 5.6, -0.06, 3.9],
            [7.4, 1.5, 8.4, 0.04, 2.8],
            [9.1, 0.3, 8.8, -0.03, 4.6],
            [4.45, 2.65, 4.7, -0.075, 3.0]
        ];
        const bambooList = lowPower ? bambooSpecs.filter((_, i) => i % 2 === 0) : bambooSpecs;
        bambooList.forEach(([x, z, height, lean, phase], idx) => {
            const stalk = new THREE.Group();
            stalk.position.set(x, -0.55, z);
            stalk.rotation.z = lean;
            const segments = 6;
            const segH = height / segments;
            const baseScale = 0.85 + ((idx * 37) % 5) * 0.08;
            for (let s = 0; s < segments; s++) {
                const taper = 1 - s * 0.095;
                const seg = new THREE.Mesh(new THREE.CylinderGeometry(0.046 * baseScale * taper, 0.06 * baseScale * taper, segH * 0.93, 7), bambooMat);
                seg.position.y = segH * (s + 0.5);
                stalk.add(seg);
                const ring = new THREE.Mesh(new THREE.TorusGeometry(0.062 * baseScale * taper, 0.009, 5, 10), bambooMat);
                ring.rotation.x = Math.PI / 2;
                ring.position.y = segH * (s + 1);
                stalk.add(ring);
                if (s >= 1) {
                    const clusters = lowPower ? 1 : 2;
                    for (let c = 0; c < clusters; c++) {
                        const pivot = new THREE.Group();
                        pivot.position.y = segH * (s + 0.45);
                        const dir = (s + c + idx) % 2 === 0 ? 1 : -1;
                        pivot.rotation.y = (idx * 1.7 + s * 0.9 + c * 2.3) % (Math.PI * 2);
                        const bladeCount = lowPower ? 2 : 3;
                        for (let b = 0; b < bladeCount; b++) {
                            const leaf = new THREE.Mesh(bambooLeafGeo, bambooLeafMat);
                            const reach = 0.32 + b * 0.15;
                            leaf.position.set(dir * reach, -0.05 - b * 0.055, (b - 1) * 0.1);
                            leaf.rotation.set(-0.2 + b * 0.18, dir * 0.2, dir * (0.5 + b * 0.18));
                            leaf.scale.setScalar((0.9 + b * 0.18) * (0.92 + (idx % 3) * 0.08));
                            pivot.add(leaf);
                        }
                        stalk.add(pivot);
                        stalk.userData = stalk.userData || {};
                        stalk.userData.clusters = stalk.userData.clusters || [];
                        stalk.userData.clusters.push({ pivot, phase: phase + s * 0.8 + c * 1.4 });
                    }
                }
            }
            bambooGrove.add(stalk);
            bambooStalks.push({ stalk, phase, lean, height });
        });
        scene.add(bambooGrove);

        const drawFallingLeaf = (ctx, w, h) => {
            ctx.clearRect(0, 0, w, h);
            const g = ctx.createLinearGradient(0, 0, w, 0);
            g.addColorStop(0, 'rgba(255,255,255,.08)');
            g.addColorStop(0.45, 'rgba(255,255,255,.95)');
            g.addColorStop(1, 'rgba(255,255,255,.16)');
            ctx.fillStyle = g;
            ctx.beginPath();
            ctx.moveTo(2, h / 2);
            ctx.quadraticCurveTo(w * 0.42, 0, w - 2, h / 2);
            ctx.quadraticCurveTo(w * 0.42, h, 2, h / 2);
            ctx.fill();
            ctx.strokeStyle = 'rgba(255,255,255,.34)';
            ctx.lineWidth = 1;
            ctx.beginPath();
            ctx.moveTo(3, h / 2);
            ctx.lineTo(w - 5, h / 2);
            ctx.stroke();
        };
        const leafFallTexture = makeTexture(64, 32, drawFallingLeaf);
        const leafFallGroup = new THREE.Group();
        const fallLeaves = [];
        const fallLeafGeo = new THREE.PlaneGeometry(0.58, 0.21);
        const fallCount = lowPower ? 20 : 42;
        const leafTints = [0x9fd3b1, 0xc3d99a, 0xefd193, 0x86bca3, 0xd6e4ae];
        for (let i = 0; i < fallCount; i++) {
            const material = new THREE.MeshBasicMaterial({
                map: leafFallTexture,
                color: leafTints[i % leafTints.length],
                transparent: true,
                opacity: 0,
                side: THREE.DoubleSide,
                depthWrite: false,
                toneMapped: false
            });
            const mesh = new THREE.Mesh(fallLeafGeo, material);
            mesh.scale.setScalar(0.85 + Math.random() * 0.95);
            leafFallGroup.add(mesh);
            fallLeaves.push({
                mesh,
                material,
                x: (Math.random() - 0.5) * 13,
                z: -2.8 + Math.random() * 6.8,
                phase: Math.random() * 11,
                offset: Math.random() * 10,
                speed: 0.42 + Math.random() * 0.4,
                sway: 0.55 + Math.random() * 0.75,
                amp: 0.35 + Math.random() * 0.65,
                rot: 0.7 + Math.random() * 1.4,
                scale: mesh.scale.x
            });
        }
        scene.add(leafFallGroup);

        // slow glowing mist banks drifting behind the pavilion
        const mistBanks = [];
        const mistPalette = [0x6b5bd0, 0x3d7fa8, 0x9a6fc4];
        for (let i = 0; i < 3; i++) {
            const mat = new THREE.SpriteMaterial({
                map: softGlow,
                color: mistPalette[i],
                transparent: true,
                opacity: 0.07,
                blending: THREE.AdditiveBlending,
                depthWrite: false,
                fog: false
            });
            const sprite = new THREE.Sprite(mat);
            sprite.scale.set(17 - i * 2.5, 4.2 + i * 0.7, 1);
            sprite.position.set(-7 + i * 5.5, 2.2 + i * 0.9, -5.5 - i * 0.8);
            root.add(sprite);
            mistBanks.push({ sprite, mat, baseX: sprite.position.x, phase: i * 2.1, speed: 0.05 + i * 0.016 });
        }

        /* --------------------------------------------------------------
           chapter worlds
           -------------------------------------------------------------- */

        const extras = createExtraWorlds({ THREE, lowPower, makeTexture, addGlow, softGlow, dotTexture });
        extras.forEach((extra) => {
            extra.group.visible = false;
            scene.add(extra.group);
        });

        const homeOnly = [sky, starPoints, water, root, fireflies, ...floaters, bambooGrove, leafFallGroup];
        const HOME_LOOK = {
            bg: 0x05070d, fog: 0x080b17, fogDensity: 0.024,
            hemiSky: 0x7781dc, hemiGround: 0x23130d, hemiIntensity: 0.72,
            moonColor: 0xbcc5ff, moonIntensity: 2.75,
            fillColor: 0x4d6cb5, fillIntensity: 0.55,
            exposure: 1.12
        };

        const worlds = [
            {
                id: 'home', name: '首页', index: '01', accent: '#e8bf86',
                title: '晚安，<br>好梦<span class="yl-title__dot yl-title__dot--accent">。</span>',
                caption: '', showActions: true,
                hintFine: '拖动环视 · 滚轮换席 · 点唱片或水面',
                hintCoarse: '单指环视 · 双指远近 · 轻点唱片',
                look: HOME_LOOK, distWide: 1, distNarrow: 1, targetWide: 1.9, targetNarrow: 1.8,
                focus: [0, 1.9, 0.15],
                extra: null
            },
            {
                id: 'news', name: '资讯', index: '02', accent: '#8fdfea',
                title: '先看<br>消息<span class="yl-title__dot yl-title__dot--accent">。</span>',
                caption: '各平台动态与演出活动，一场不落。', showActions: false,
                hintFine: '拖动环视 · 点击画屏 · 滚轮换席',
                hintCoarse: '单指环视 · 轻点画屏',
                focus: [0, 2.25, 0.3],
                extra: extras[1]
            },
            {
                id: 'music', name: '听歌', index: '03', accent: '#b7a6ff',
                title: '把歌<br>听完<span class="yl-title__dot yl-title__dot--accent">。</span>',
                caption: '无损曲库与播放器，想听就听。', showActions: false,
                hintFine: '拖动环视 · 点唱片 · 滚轮换席',
                hintCoarse: '单指环视 · 轻点唱片',
                focus: [0, 1.95, 0],
                extra: extras[0]
            },
            {
                id: 'gallery', name: '资源', index: '04', accent: '#ffa184',
                title: '把现场<br>留住<span class="yl-title__dot yl-title__dot--accent">。</span>',
                caption: '演出记忆与美图集锦，慢慢翻。', showActions: false,
                hintFine: '拖动环视 · 点亮灯盏 · 滚轮换席',
                hintCoarse: '单指环视 · 点亮灯盏',
                focus: [0, 1.15, 0],
                extra: extras[2]
            },
            {
                id: 'play', name: '娱乐', index: '05', accent: '#9de6b4',
                title: '去凑个<br>热闹<span class="yl-title__dot yl-title__dot--accent">。</span>',
                caption: '粉丝社区、世界与音游，都在这席。', showActions: false,
                hintFine: '拖动环视 · 拨动星环 · 滚轮换席',
                hintCoarse: '单指环视 · 拨动星环',
                focus: [0, 1.95, 0],
                extra: extras[3]
            }
        ];

        for (let i = 0; i < worlds.length; i++) {
            const world = worlds[i];
            world.focusVec = new THREE.Vector3(world.focus[0], world.focus[1], world.focus[2]);
            if (world.extra) {
                const extra = world.extra;
                world.look = extra.look;
                world.distWide = extra.distWide;
                world.distNarrow = extra.distNarrow;
                world.targetWide = extra.targetWide;
                world.targetNarrow = extra.targetNarrow;
            }
        }
        /* --------------------------------------------------------------
           mist transition overlay
           -------------------------------------------------------------- */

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
                uGlowA: { value: new THREE.Color('#e8bf86') },
                uGlowB: { value: new THREE.Color('#b7a6ff') }
            },
            vertexShader: /* glsl */ `
                varying vec2 vUv;
                void main() {
                    vUv = uv;
                    gl_Position = vec4(position.xy, 0.0, 1.0);
                }
            `,
            fragmentShader: /* glsl */ `
                uniform float uP;
                uniform float uFlash;
                uniform float uTime;
                uniform float uDir;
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

                    vec3 tint = mix(uGlowA, uGlowB, clamp(0.2 + uv.y * 0.55 + (n - 0.5) * 0.5, 0.0, 1.0));
                    float cloud = smoothstep(0.28, 0.74, n);

                    // ink-wash flash that briefly masks the world swap
                    float flash = pow(uFlash, 0.85);
                    float veil = smoothstep(0.55, 1.0, r) * 0.34 * sin(clamp(uP, 0.0, 1.0) * 3.14159);
                    float alpha = flash * (0.86 + 0.12 * cloud) + veil;
                    alpha = clamp(alpha, 0.0, 0.975);

                    // luminous breath expanding outward from the focal point
                    float grow = sin(clamp(uP, 0.0, 1.0) * 3.14159);
                    float ringR = mix(0.04, 0.66, grow);
                    float bloom = exp(-pow((r - ringR) * 6.5, 2.0)) * (0.10 + 0.3 * flash + 0.18 * grow);
                    float spark = step(0.986, hash(floor(q * vec2(180.0, 105.0)) + floor(uP * 13.0))) * (0.2 + 0.8 * grow);

                    vec3 col = mix(vec3(0.006, 0.008, 0.018), tint * 0.07, cloud * 0.6 + flash * 0.1);
                    col += tint * bloom * 0.5;
                    col += vec3(1.0, 0.88, 0.68) * spark * bloom * 0.35;

                    gl_FragColor = vec4(col, alpha);
                    #include <colorspace_fragment>
                }
            `
        });
        mistScene.add(new THREE.Mesh(new THREE.PlaneGeometry(2, 2), mistMaterial));

        /* --------------------------------------------------------------
           chapter UI state
           -------------------------------------------------------------- */

        const mainEl = document.getElementById('yl-main');
        const kickerEl = document.getElementById('yl-kicker');
        const titleEl = document.getElementById('yl-title');
        const captionEl = document.getElementById('yl-caption');
        const actionsEl = document.getElementById('yl-actions');
        const hintEl = document.getElementById('yl-hint');
        const hintFineEl = document.getElementById('yl-hint-fine');
        const hintCoarseEl = document.getElementById('yl-hint-coarse');
        const navButtons = Array.from(document.querySelectorAll('.yl-chapter'));

        let activeWorld = 0;
        let pendingWorld = -1;
        let transitioning = false;
        let transitionTime = 0;
        let transitionSwitched = false;
        let transitionDir = 1;
        let transitionP = 0;
        let lastWheelSwitch = 0;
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

        function updateCopy(world, index) {
            if (kickerEl) kickerEl.textContent = `${world.index} / ${world.name}`;
            if (titleEl) titleEl.innerHTML = world.title;
            if (captionEl) {
                captionEl.textContent = world.caption || '';
                captionEl.hidden = !world.caption;
            }
            if (actionsEl) actionsEl.hidden = !world.showActions;
            if (mainEl) {
                mainEl.dataset.layout = world.showActions ? 'hero' : 'chapter';
                mainEl.classList.remove('is-enter');
                void mainEl.offsetWidth;
                mainEl.classList.add('is-enter');
            }
            if (hintFineEl) hintFineEl.textContent = world.hintFine;
            if (hintCoarseEl) hintCoarseEl.textContent = world.hintCoarse;
            if (hintEl) {
                hintEl.classList.remove('is-hidden');
                window.__ylStartHintTimer?.();
            }
            app.style.setProperty('--yl-accent', world.accent);
            app.dataset.world = world.id;
            document.title = world.id === 'home' ? '银临茶舍 · 晚安，好梦' : `银临茶舍 · ${world.name}`;
            markNav(index);
        }

        function applyWorld(index, syncHash = true, entering = false) {
            activeWorld = index;
            app.classList.remove('is-transitioning');
            const world = worlds[index];
            homeOnly.forEach((item) => {
                if (item) item.visible = index === 0;
            });
            extras.forEach((extra) => {
                const on = extra === world.extra;
                extra.group.visible = on;
                extra.group.position.set(0, 1.95, 0);
                extra.group.rotation.set(0, 0, 0);
                if (on) {
                    extra.group.scale.setScalar(entering ? 0.86 : 1);
                    if (entering) extra.group.rotation.y = transitionDir * 0.34;
                    extra.enter?.(entering ? 0 : 1);
                } else {
                    extra.group.scale.setScalar(1);
                }
            });
            root.scale.setScalar(index === 0 && entering ? 0.86 : 1);
            root.position.set(0, index === 0 && entering ? -0.26 : 0, 0);
            root.rotation.set(0, index === 0 && entering ? transitionDir * 0.2 : 0, 0);
            bambooGrove.rotation.set(0, 0, 0);
            leafFallGroup.rotation.set(0, 0, 0);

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

            state.theta = state.thetaT = 0.12;
            state.phi = state.phiT = 1.34;
            state.zoom = state.zoomT = 1;
            state.idle = 0;
            state.mx = state.my = state.pmx = state.pmy = 0;
            state.hoverPick = null;
            state.lastInteract = now();
            target.y = size.aspect < 0.8 ? world.targetNarrow : world.targetWide;

            updateCopy(world, index);
            if (syncHash) {
                try {
                    history.replaceState(null, '', `#${world.id}`);
                } catch (error) {
                    location.hash = world.id;
                }
            }
        }

        function requestWorld(rawIndex, dir = 0, instant = false) {
            const index = ((rawIndex % worlds.length) + worlds.length) % worlds.length;
            if (transitioning || index === activeWorld) {
                if (!transitioning && index === activeWorld) markNav(index);
                return;
            }
            if (instant || motionOff) {
                transitioning = false;
                transitionSwitched = false;
                transitionP = 0;
                pendingWorld = -1;
                mistMaterial.uniforms.uP.value = 0;
                mistMaterial.uniforms.uFlash.value = 0;
                applyWorld(index, true, false);
                lastWheelSwitch = performance.now();
                return;
            }
            pendingWorld = index;
            transitionDir = dir !== 0 ? dir : (index > activeWorld ? 1 : -1);
            transitioning = true;
            transitionTime = 0;
            transitionSwitched = false;
            transitionP = 0;
            transFromPos.copy(camera.position);
            transFromLook.copy(cameraLook);
            transSrcFocus.copy(worlds[activeWorld].focusVec);
            transDstFocus.copy(worlds[index].focusVec);
            state.spinBoost = Math.max(state.spinBoost, 0.6);
            state.lampPulse = Math.max(state.lampPulse, 0.85);
            state.recordPulse = Math.max(state.recordPulse, 0.9);
            state.windGust = 1;
            worlds[activeWorld].extra?.exit?.();
            markNav(index);
            hideHint();
            state.dragging = false;
            state.hoverPick = null;
            canvas.style.cursor = 'grab';
            app.classList.add('is-transitioning');
            mistMaterial.uniforms.uGlowA.value.set(worlds[activeWorld].accent);
            mistMaterial.uniforms.uGlowB.value.set(worlds[index].accent);
            mistMaterial.uniforms.uDir.value = transitionDir;
            mistMaterial.uniforms.uP.value = 0;
            mistMaterial.uniforms.uFlash.value = 0;
            mistMaterial.uniforms.uTime.value = 0;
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
            } else {
                root.scale.setScalar(1 + 0.22 * e);
                root.position.y = 0.14 * e;
                root.rotation.y = transitionDir * 0.22 * e;
                bambooGrove.rotation.y = transitionDir * 0.14 * e;
                leafFallGroup.rotation.y = transitionDir * 0.2 * e;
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
            } else {
                root.scale.setScalar(0.86 + 0.14 * e);
                root.position.set(0, -(1 - e) * 0.26, 0);
                root.rotation.set(0, transitionDir * (1 - e) * 0.2, 0);
                bambooGrove.rotation.set(0, 0, 0);
                leafFallGroup.rotation.set(0, 0, 0);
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
            root.scale.setScalar(1);
            root.position.set(0, 0, 0);
            root.rotation.set(0, 0, 0);
            bambooGrove.rotation.set(0, 0, 0);
            leafFallGroup.rotation.set(0, 0, 0);
            extras.forEach((extra) => {
                extra.group.position.set(0, 1.95, 0);
                extra.group.scale.setScalar(1);
                extra.group.rotation.set(0, 0, 0);
                extra.enter?.(1);
            });
            lastWheelSwitch = performance.now();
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
            const flashAge = Math.abs(transitionTime - TRANS_OUT);
            const rawFlash = Math.max(0, 1 - flashAge / 0.24);
            mistMaterial.uniforms.uFlash.value = rawFlash * rawFlash * (3 - 2 * rawFlash);
        }

        navButtons.forEach((button, i) => {
            button.addEventListener('click', () => requestWorld(i));
        });

        const hashAliases = { tea: 'home', watch: 'news', listen: 'music', gather: 'gallery' };
        const hashToIndex = (hash) => {
            const raw = (hash || '').replace(/^#/, '').toLowerCase();
            const key = hashAliases[raw] || raw;
            const found = worlds.findIndex((world) => world.id === key);
            return found >= 0 ? found : 0;
        };

        /* --------------------------------------------------------------
           camera & interaction state
           -------------------------------------------------------------- */

        const state = {
            theta: 0.12,
            phi: 1.34,
            thetaT: 0.12,
            phiT: 1.34,
            zoom: 1,
            zoomT: 1,
            baseR: 12,
            mx: 0,
            my: 0,
            pmx: 0,
            pmy: 0,
            idle: 0,
            lastInteract: performance.now() / 1000,
            spinBoost: 0,
            lampPulse: 0,
            recordPulse: 0,
            windGust: 0,
            dragging: false,
            moved: 0,
            downT: 0,
            velX: 0,
            velY: 0,
            hoverPick: null
        };

        const now = () => performance.now() / 1000;
        const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
        const raycaster = new THREE.Raycaster();
        const pointerNdc = new THREE.Vector2();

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
            let baseR;
            if (aspect < 1) baseR = THREE.MathUtils.lerp(16.9, 14.9, clamp((aspect - 0.45) / 0.55, 0, 1));
            else baseR = THREE.MathUtils.lerp(14.9, 13.0, clamp((aspect - 1) / 0.65, 0, 1));
            state.baseR = baseR;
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
            starMaterial.uniforms.uPixelRatio.value = renderer.getPixelRatio();
        }
        resize();
        window.addEventListener('resize', resize, { passive: true });

        function pickAt(clientX, clientY) {
            const rect = canvas.getBoundingClientRect();
            pointerNdc.set(((clientX - rect.left) / rect.width) * 2 - 1, -((clientY - rect.top) / rect.height) * 2 + 1);
            raycaster.setFromCamera(pointerNdc, camera);
            const currentExtra = activeWorld > 0 ? worlds[activeWorld].extra : null;
            const picks = currentExtra ? currentExtra.pickables : pickables;
            const hits = raycaster.intersectObjects(picks, false);
            if (hits.length) {
                return { type: hits[0].object.userData.pick, object: hits[0].object, point: hits[0].point };
            }
            if (activeWorld === 0) {
                const ray = raycaster.ray;
                if (Math.abs(ray.direction.y) > 0.00001) {
                    const t = (-0.55 - ray.origin.y) / ray.direction.y;
                    if (t > 0) return { type: 'water', point: ray.origin.clone().addScaledVector(ray.direction, t) };
                }
            }
            return null;
        }

        function handleHit(hit) {
            if (!hit) return;
            if (activeWorld === 0) {
                if (hit.type === 'moon') triggerRecord();
                else if (hit.type === 'pavilion') state.lampPulse = 1;
                else if (hit.type === 'water') spawnRipple(hit.point);
                return;
            }
            const extra = worlds[activeWorld].extra;
            if (extra && typeof extra.onClick === 'function') extra.onClick(hit);
        }

        function spawnRipple(point) {
            if (motionOff) return;
            const rp = ripples[rippleCursor];
            rp.set(point.x, point.z, elapsed, 1);
            rippleCursor = (rippleCursor + 1) % ripples.length;
            if (state.lampPulse < 0.15) state.lampPulse = 0.25;
        }

        function triggerRecord() {
            state.spinBoost = 1;
            state.recordPulse = 1;
            if (motionOff) return;
            let targetRing = soundRings.find((ring) => ring.age > 2.7) || soundRings.reduce((a, b) => (a.age > b.age ? a : b));
            targetRing.age = 0;
            targetRing.mesh.visible = true;
        }

        const pointers = new Map();
        let pinchDist = 0;
        let pinchZoom = 1;

        const endPointer = (event) => {
            const p = pointers.get(event.pointerId);
            if (!p) return;
            pointers.delete(event.pointerId);
            if (pointers.size === 1) {
                const remaining = Array.from(pointers.values())[0];
                state.dragging = true;
                state.moved = 99;
                state.downT = performance.now();
                state.lastX = remaining.x;
                state.lastY = remaining.y;
                state.velX = 0;
                state.velY = 0;
                return;
            }
            if (pointers.size === 0) {
                const wasDragging = state.dragging;
                state.dragging = false;
                canvas.style.cursor = state.hoverPick ? 'pointer' : 'grab';
                if (wasDragging && state.moved < 6 && performance.now() - state.downT < 650) {
                    handleHit(pickAt(event.clientX, event.clientY));
                } else if (wasDragging && !motionOff) {
                    state.thetaT = clamp(state.thetaT - state.velX * 0.12, -0.62, 0.74);
                    state.phiT = clamp(state.phiT - state.velY * 0.085, 1.1, 1.48);
                }
            }
        };

        canvas.addEventListener('pointerdown', (event) => {
            if (transitioning) return;
            if (event.pointerType === 'mouse' && event.button !== 0) return;
            canvas.setPointerCapture?.(event.pointerId);
            pointers.set(event.pointerId, { x: event.clientX, y: event.clientY });
            state.lastInteract = now();
            hideHint();
            if (pointers.size === 1) {
                state.dragging = true;
                state.moved = 0;
                state.downT = performance.now();
                state.lastX = event.clientX;
                state.lastY = event.clientY;
                state.velX = 0;
                state.velY = 0;
                canvas.style.cursor = 'grabbing';
            } else if (pointers.size === 2) {
                state.dragging = false;
                state.moved = 99;
                const [a, b] = Array.from(pointers.values());
                pinchDist = Math.hypot(a.x - b.x, a.y - b.y);
                pinchZoom = state.zoomT;
            }
        });

        canvas.addEventListener('pointermove', (event) => {
            if (transitioning) return;
            const p = pointers.get(event.pointerId);
            if (p) {
                const dx = event.clientX - p.x;
                const dy = event.clientY - p.y;
                p.x = event.clientX;
                p.y = event.clientY;
                if (pointers.size === 2) {
                    const [a, b] = Array.from(pointers.values());
                    const dist = Math.hypot(a.x - b.x, a.y - b.y);
                    if (pinchDist > 0 && dist > 0) {
                        state.zoomT = clamp(pinchZoom * (pinchDist / dist), 0.84, 1.28);
                    }
                    state.lastInteract = now();
                    return;
                }
                if (state.dragging) {
                    state.thetaT = clamp(state.thetaT - dx * 0.0037, -0.62, 0.74);
                    state.phiT = clamp(state.phiT - dy * 0.0022, 1.1, 1.48);
                    state.moved += Math.abs(dx) + Math.abs(dy);
                    state.velX = dx;
                    state.velY = dy;
                    state.lastInteract = now();
                }
                return;
            }
            state.mx = clamp(((event.clientX / size.w) - 0.5) * 2, -1, 1);
            state.my = clamp(-((event.clientY / size.h) - 0.5) * 2, -1, 1);
            if (event.pointerType === 'mouse' && !state.dragging) {
                const hit = pickAt(event.clientX, event.clientY);
                state.hoverPick = hit && hit.type !== 'water' ? hit.type : null;
                canvas.style.cursor = state.hoverPick ? 'pointer' : 'grab';
            }
        });

        canvas.addEventListener('pointerup', endPointer);
        canvas.addEventListener('pointercancel', endPointer);
        canvas.addEventListener('pointerleave', () => {
            if (!state.dragging) {
                state.mx = 0;
                state.my = 0;
                state.hoverPick = null;
                canvas.style.cursor = 'grab';
            }
        });

        canvas.addEventListener('wheel', (event) => {
            event.preventDefault();
            const ms = performance.now();
            if (transitioning || ms - lastWheelSwitch < 900) return;
            const delta = Math.abs(event.deltaY) >= Math.abs(event.deltaX) ? event.deltaY : event.deltaX;
            if (Math.abs(delta) < 6) return;
            const dir = delta > 0 ? 1 : -1;
            lastWheelSwitch = ms;
            hideHint();
            requestWorld((activeWorld + dir + worlds.length) % worlds.length, dir);
        }, { passive: false });

        canvas.addEventListener('dblclick', () => {
            state.thetaT = 0.12;
            state.phiT = 1.34;
            state.zoomT = 1;
            state.lastInteract = now();
        });

        window.addEventListener('keydown', (event) => {
            const dialog = document.getElementById('yl-download');
            if (dialog?.open || event.metaKey || event.ctrlKey || event.altKey) return;
            const tag = event.target && event.target.tagName;
            if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return;

            if (event.key >= '1' && event.key <= '5') {
                requestWorld(Number(event.key) - 1);
                hideHint();
                event.preventDefault();
                return;
            }
            if (event.key === 'PageDown' || event.key === 'PageUp') {
                const dir = event.key === 'PageDown' ? 1 : -1;
                requestWorld((activeWorld + dir + worlds.length) % worlds.length, dir);
                hideHint();
                event.preventDefault();
                return;
            }
            if (transitioning) return;

            let handled = true;
            const step = 0.085;
            switch (event.key) {
                case 'ArrowLeft': state.thetaT = clamp(state.thetaT + step, -0.62, 0.74); break;
                case 'ArrowRight': state.thetaT = clamp(state.thetaT - step, -0.62, 0.74); break;
                case 'ArrowUp': state.phiT = clamp(state.phiT - step * 0.55, 1.1, 1.48); break;
                case 'ArrowDown': state.phiT = clamp(state.phiT + step * 0.55, 1.1, 1.48); break;
                case '+':
                case '=': state.zoomT = clamp(state.zoomT * 0.93, 0.84, 1.28); break;
                case '-':
                case '_': state.zoomT = clamp(state.zoomT * 1.07, 0.84, 1.28); break;
                case 'm':
                case 'M': if (activeWorld === 0) triggerRecord(); break;
                case '0':
                case 'Home': state.thetaT = 0.12; state.phiT = 1.34; state.zoomT = 1; break;
                default: handled = false;
            }
            if (handled) {
                state.lastInteract = now();
                hideHint();
                event.preventDefault();
            }
        });

        motionListeners.push((off) => {
            if (off && transitioning) {
                transitioning = false;
                transitionSwitched = false;
                transitionP = 0;
                mistMaterial.uniforms.uP.value = 0;
                mistMaterial.uniforms.uFlash.value = 0;
                const target = pendingWorld >= 0 ? pendingWorld : activeWorld;
                pendingWorld = -1;
                applyWorld(target, true, false);
                lastWheelSwitch = performance.now();
            }
        });

        /* --------------------------------------------------------------
           animation loop
           -------------------------------------------------------------- */

        let elapsed = 0;
        let lastFrame = performance.now();
        let firstFrame = true;

        function updateCamera(dt, t) {
            const smooth = motionOff ? 1 : 1 - Math.exp(-dt * 5.2);
            const idleWanted = !motionOff && !state.dragging && (now() - state.lastInteract > 4.2) ? 1 : 0;
            state.idle += (idleWanted - state.idle) * (motionOff ? 1 : 1 - Math.exp(-dt * 1.5));
            state.theta += (state.thetaT - state.theta) * smooth;
            state.phi += (state.phiT - state.phi) * smooth;
            state.zoom += (state.zoomT - state.zoom) * smooth;
            state.pmx += ((motionOff ? 0 : state.mx) - state.pmx) * (motionOff ? 1 : 1 - Math.exp(-dt * 3.2));
            state.pmy += ((motionOff ? 0 : state.my) - state.pmy) * (motionOff ? 1 : 1 - Math.exp(-dt * 3.2));

            const theta = state.theta + state.idle * Math.sin(t * 0.085) * 0.055;
            const phi = state.phi + state.idle * Math.sin(t * 0.06 + 1.2) * 0.011;
            const world = worlds[activeWorld];
            target.y = size.aspect < 0.8 ? world.targetNarrow : world.targetWide;
            const r = state.baseR * state.zoom * (size.aspect < 1 ? world.distNarrow : world.distWide);
            const sinPhi = Math.sin(phi);
            const orbitX = target.x + r * sinPhi * Math.sin(theta) + state.pmx * 0.32;
            const orbitY = target.y + r * Math.cos(phi) - state.pmy * 0.13;
            const orbitZ = target.z + r * sinPhi * Math.cos(theta);
            transLook.set(target.x - state.pmx * 0.11, target.y + state.pmy * 0.055, target.z);

            if (transitioning && !motionOff) {
                if (!transitionSwitched) {
                    const p = clamp(transitionTime / TRANS_OUT, 0, 1);
                    const e = p < 0.5 ? 4 * p * p * p : 1 - Math.pow(-2 * p + 2, 3) / 2;
                    transDiveDir.copy(transFromPos).sub(transSrcFocus);
                    const dist = Math.max(0.001, transDiveDir.length());
                    transDiveDir.divideScalar(dist);
                    const diveDist = Math.min(0.6, dist * 0.1);
                    transDivePos.copy(transSrcFocus).addScaledVector(transDiveDir, diveDist);
                    transDivePos.y -= 0.05 * e;
                    camera.position.lerpVectors(transFromPos, transDivePos, e);
                    cameraLook.lerpVectors(transFromLook, transSrcFocus, e);
                    camera.lookAt(cameraLook);
                    return;
                }
                const q = clamp((transitionTime - TRANS_OUT) / TRANS_IN, 0, 1);
                const e = 1 - Math.pow(1 - q, 3);
                transOrbitPos.set(orbitX, orbitY, orbitZ);
                transDiveDir.copy(transOrbitPos).sub(transDstFocus);
                const dist = Math.max(0.001, transDiveDir.length());
                transDiveDir.divideScalar(dist);
                const startDist = Math.min(0.85, dist * 0.11);
                transDivePos.copy(transDstFocus).addScaledVector(transDiveDir, startDist);
                camera.position.lerpVectors(transDivePos, transOrbitPos, e);
                cameraLook.lerpVectors(transDstFocus, transLook, e);
                camera.lookAt(cameraLook);
                return;
            }

            camera.position.copy(transOrbitPos.set(orbitX, orbitY, orbitZ));
            cameraLook.copy(transLook);
            camera.lookAt(cameraLook);
        }

        function animate(dt, t) {
            state.spinBoost *= Math.exp(-dt * 1.15);
            state.lampPulse *= Math.exp(-dt * 1.35);
            state.recordPulse *= Math.exp(-dt * 1.6);
            state.windGust *= Math.exp(-dt * 0.85);
            const gustWave = 0.5 + 0.5 * Math.sin(t * 0.21 + 0.6);
            const wind = state.windGust + Math.pow(gustWave, 3) * 0.55;

            // record spin
            recordMesh.rotation.z -= dt * (0.09 + state.spinBoost * 2.75);

            // halos & orbit
            haloViolet.material.opacity = 0.44 + state.recordPulse * 0.24 + Math.sin(t * 0.55) * 0.035;
            haloViolet.scale.setScalar(8.4 + state.recordPulse * 0.6 + Math.sin(t * 0.42) * 0.32);
            haloAmber.material.opacity = 0.2 + state.recordPulse * 0.16 + state.lampPulse * 0.06 + Math.sin(t * 0.74 + 1.1) * 0.025;
            orbitRing.rotation.z += dt * 0.035;

            // sound rings
            for (const ring of soundRings) {
                if (!ring.mesh.visible) continue;
                ring.age += dt;
                const s = 2.1 + ring.age * 1.36;
                ring.mesh.scale.setScalar(s);
                ring.material.opacity = Math.max(0, 1 - ring.age / 2.7) * 0.58;
                if (ring.age > 2.7) ring.mesh.visible = false;
            }

            // pavilion lights
            const lampBoost = state.lampPulse;
            shojiMaterial.emissiveIntensity = 1.0 + lampBoost * 0.65 + Math.sin(t * 2.1) * 0.025;
            lanternBodyMaterial.emissiveIntensity = (lowPower ? 1.9 : 2.2) + lampBoost * 0.9 + Math.sin(t * 1.8) * 0.06;
            interiorLight.intensity = (lowPower ? 9 : 12) * (1 + lampBoost * 0.95);
            warmGlow.material.opacity = 0.18 + lampBoost * 0.14 + Math.sin(t * 1.7) * 0.01;

            for (const lantern of lanterns) {
                const swing = 0.042 + lampBoost * 0.09;
                lantern.pivot.rotation.z = Math.sin(t * 0.82 + lantern.phase) * swing;
                lantern.pivot.rotation.x = Math.cos(t * 0.61 + lantern.phase * 1.3) * swing * 0.55;
                lantern.glow.material.opacity = 0.46 + lampBoost * 0.2 + Math.sin(t * 2.3 + lantern.phase) * 0.035;
                lantern.light.intensity = (lowPower ? 2.8 : 3.6) * (1 + lampBoost * 0.85);
            }

            // teapot steam
            for (const sprite of steamSprites) {
                const cycle = (t * 0.16 + sprite.userData.phase) % 2.2;
                const k = cycle / 2.2;
                sprite.position.y = sprite.userData.baseY + k * 0.52;
                sprite.position.x = sprite.userData.baseX + Math.sin(t * 0.55 + sprite.userData.phase) * 0.04 + k * 0.03;
                const fade = Math.sin(Math.min(1, k) * Math.PI);
                sprite.material.opacity = fade * 0.15;
                const scale = 0.2 + k * 0.34;
                sprite.scale.set(scale, scale, 1);
            }

            // floating water lanterns
            for (const floater of floaters) {
                const data = floater.userData;
                const a = data.angle + t * data.speed;
                floater.position.x = Math.sin(a) * data.radius;
                floater.position.z = Math.cos(a) * data.radius;
                floater.position.y = -0.45 + Math.sin(t * 1.05 + data.phase) * 0.018;
                floater.rotation.y = a;
            }

            // fireflies
            const pos = fireflyGeo.attributes.position.array;
            for (let i = 0; i < fireflyCount; i++) {
                const b = fBase[i];
                pos[i * 3] = b.x + Math.sin(t * b.speed + b.phase) * b.amp;
                pos[i * 3 + 1] = b.y + Math.sin(t * b.speed * 1.3 + b.phase * 1.7) * b.amp * 0.55;
                pos[i * 3 + 2] = b.z + Math.cos(t * b.speed * 0.8 + b.phase) * b.amp;
            }
            fireflyGeo.attributes.position.needsUpdate = true;

            // bamboo grove swaying in the night breeze
            for (const item of bambooStalks) {
                const sway = (Math.sin(t * 0.82 + item.phase) * 0.032 + Math.sin(t * 1.57 + item.phase * 1.7) * 0.013) * (1 + wind * 1.45);
                item.stalk.rotation.z = item.lean + sway + wind * 0.02;
                item.stalk.rotation.x = Math.cos(t * 0.56 + item.phase) * 0.015 * (1 + wind);
                const clusters = item.stalk.userData.clusters;
                if (clusters) {
                    for (const c of clusters) {
                        c.pivot.rotation.z = Math.sin(t * 1.35 + c.phase) * 0.105 + Math.sin(t * 2.25 + c.phase * 1.3) * 0.048 + wind * 0.085 * Math.sin(t * 3.1 + c.phase);
                    }
                }
            }

            // scattered bamboo leaves drifting across the stage
            for (const leaf of fallLeaves) {
                const span = 10;
                leaf.offset += dt * leaf.speed * (1 + wind * 1.7);
                const cycle = ((leaf.offset % span) + span) % span;
                const mesh = leaf.mesh;
                const drift = (cycle - span * 0.5) * (0.3 + wind * 0.2);
                mesh.position.set(
                    leaf.x + Math.sin(t * leaf.sway + leaf.phase) * leaf.amp + drift,
                    8.4 - cycle * 1.14,
                    leaf.z + Math.cos(t * leaf.sway * 0.72 + leaf.phase) * leaf.amp * 0.75
                );
                mesh.rotation.set(
                    t * leaf.rot * 0.65 + leaf.phase,
                    t * leaf.rot + leaf.phase * 2.1,
                    Math.sin(t * 1.15 + leaf.phase) * 0.9
                );
                const fade = Math.min(1, cycle / 1.1) * Math.min(1, (span - cycle) / 1.6);
                leaf.material.opacity = 0.78 * fade;
            }

            // drifting mist banks
            for (const bank of mistBanks) {
                bank.sprite.position.x = bank.baseX + Math.sin(t * bank.speed + bank.phase) * 3.4;
                bank.sprite.position.y = 2.2 + Math.sin(t * bank.speed * 1.6 + bank.phase) * 0.35;
                bank.mat.opacity = 0.055 + 0.022 * Math.sin(t * 0.22 + bank.phase * 1.4) + state.windGust * 0.02;
                bank.sprite.scale.x = 17 + Math.sin(t * 0.18 + bank.phase) * 1.6;
            }

            // uniforms
            skyMaterial.uniforms.uTime.value = t;
            starMaterial.uniforms.uTime.value = t;
            waterMaterial.uniforms.uTime.value = t;
        }

        function frame(ms) {
            window.requestAnimationFrame(frame);
            const wallDt = Math.max(0, (ms - lastFrame) / 1000);
            const rawDt = Math.min(0.06, wallDt);
            lastFrame = ms;
            const dt = motionOff ? 0 : rawDt;
            if (dt > 0) {
                elapsed += dt;
                // 转场按真实时间推进，低帧率设备上也不会被拖成慢动作
                if (transitioning) updateTransition(Math.min(0.3, wallDt));
                if (activeWorld === 0) animate(dt, elapsed);
                else worlds[activeWorld].extra?.update(dt, elapsed);
            }

            updateCamera(dt, elapsed);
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
                window.__ylStartHintTimer?.();
            }
        }

        // initial world from hash (e.g. /#listen), then first paint
        applyWorld(hashToIndex(location.hash), false);
        updateCamera(0, 0);
        window.requestAnimationFrame(frame);
    }
}
