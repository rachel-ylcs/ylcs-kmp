export function createBixiMaterials({ THREE, basePath, makeTexture }) {
    const loader = new THREE.TextureLoader();
    function surface(name, colorSpace = THREE.SRGBColorSpace) {
        const texture = loader.load(basePath + `bixi-${name}.webp`);
        texture.name = name;
        texture.colorSpace = colorSpace;
        texture.anisotropy = 4;
        return texture;
    }

    const wood = surface('walnut');
    const timber = new THREE.MeshStandardMaterial({
        color: '#b6a498', map: wood, bumpMap: wood, bumpScale: 0.033, roughness: 0.72
    });
    const lacquer = new THREE.MeshPhysicalMaterial({
        color: '#9d7c6b', map: wood, bumpMap: wood, bumpScale: 0.014, roughness: 0.57, clearcoat: 0.24, clearcoatRoughness: 0.54
    });
    const cloth = surface('weave');
    const weave = new THREE.MeshStandardMaterial({
        color: '#bca895', map: cloth, bumpMap: cloth, bumpScale: 0.048, roughness: 0.94
    });
    const glaze = surface('celadon');
    const celadon = new THREE.MeshPhysicalMaterial({
        color: '#d6e5dd', map: glaze, roughness: 0.26, clearcoat: 0.59, clearcoatRoughness: 0.32
    });
    const porcelain = celadon.clone();
    porcelain.color.set('#f2e6cd');
    const slate = celadon.clone();
    slate.color.set('#6b838e');
    slate.roughness = 0.42;
    slate.clearcoat = 0.29;
    const tea = new THREE.MeshPhysicalMaterial({ color: '#8e522b', roughness: 0.18, clearcoat: 0.75, clearcoatRoughness: 0.24 });

    const paperUniforms = { uFiber: { value: surface('paper') }, uLight: { value: 0 }, uTime: { value: 0 } };
    const paper = new THREE.ShaderMaterial({
        uniforms: paperUniforms,
        vertexShader: `
            varying vec2 vUv;
            void main() {
                vUv = uv;
                gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
            }
        `,
        fragmentShader: `
            uniform sampler2D uFiber;
            uniform float uLight;
            uniform float uTime;
            varying vec2 vUv;
            void main() {
                vec3 fiber = texture2D(uFiber, vUv).rgb;
                vec2 p = vUv - vec2(0.51 + sin(uTime * 3.1) * 0.035, 0.30);
                float light = exp(-dot(p * vec2(2.5, 1.6), p * vec2(2.5, 1.6)));
                float edge = smoothstep(0.01, 0.12, min(min(vUv.x, vUv.y), min(1.0 - vUv.x, 1.0 - vUv.y)));
                float flicker = 0.94 + 0.046 * sin(uTime * 8.0) + 0.027 * sin(uTime * 15.6);
                vec3 paper = mix(fiber * vec3(0.47, 0.24, 0.15), fiber * vec3(1.2, 1.0, 0.77), light * flicker);
                paper *= mix(0.74, 1.07 + uLight * 0.60, edge);
                gl_FragColor = vec4(paper, 1.0);
                #include <colorspace_fragment>
            }
        `
    });

    const foliage = makeTexture(128, 256, (ctx, w, h) => {
        const pigment = ctx.createLinearGradient(0, 0, w, 0);
        pigment.addColorStop(0, '#2b4639');
        pigment.addColorStop(0.42, '#64826a');
        pigment.addColorStop(0.52, '#98a081');
        pigment.addColorStop(0.56, '#516e58');
        pigment.addColorStop(1, '#203d36');
        ctx.fillStyle = pigment;
        ctx.fillRect(0, 0, w, h);
        ctx.strokeStyle = 'rgba(199,204,157,0.32)';
        ctx.lineWidth = 1.15;
        for (let i = 0; i < 26; i++) {
            const y = i * h / 26;
            ctx.beginPath();
            ctx.moveTo(0, y - 26);
            ctx.quadraticCurveTo(w * 0.38, y - 11, w * 0.51, y);
            ctx.quadraticCurveTo(w * 0.72, y - 10, w, y - 32);
            ctx.stroke();
        }
        ctx.strokeStyle = 'rgba(230,227,176,0.46)';
        ctx.beginPath();
        ctx.moveTo(w * 0.51, h);
        ctx.lineTo(w * 0.51, 0);
        ctx.stroke();
    });
    const leaf = new THREE.MeshStandardMaterial({
        map: foliage, roughness: 0.58, emissive: '#152820', emissiveIntensity: 0.35, side: THREE.DoubleSide
    });
    const stalk = new THREE.MeshStandardMaterial({ color: '#587258', roughness: 0.65, emissive: '#192721', side: THREE.DoubleSide });
    const stem = new THREE.MeshStandardMaterial({ color: '#684f36', map: wood, roughness: 0.91, side: THREE.DoubleSide });
    const frost = makeTexture(128, 256, (ctx, w, h) => {
        const pigment = ctx.createRadialGradient(w * 0.52, h * 0.54, 0, w * 0.52, h * 0.54, w * 0.59);
        pigment.addColorStop(0, 'rgba(245,250,255,0.98)');
        pigment.addColorStop(0.57, 'rgba(229,239,249,0.79)');
        pigment.addColorStop(1, 'rgba(213,228,243,0)');
        ctx.fillStyle = pigment;
        ctx.fillRect(0, 0, w, h);
        ctx.globalCompositeOperation = 'source-atop';
        for (let i = 0; i < 620; i++) {
            const x = Math.random() * w;
            const y = Math.random() * h;
            ctx.fillStyle = i % 3 ? 'rgba(255,255,255,0.43)' : 'rgba(155,181,206,0.38)';
            ctx.fillRect(x, y, 1 + Math.random() * 2.7, 1 + Math.random() * 1.9);
        }
    });
    const snowLeaf = new THREE.MeshStandardMaterial({
        color: '#f0f7ff', map: frost, alphaTest: 0.38, roughness: 0.91, side: THREE.DoubleSide,
        polygonOffset: true, polygonOffsetFactor: -1, polygonOffsetUnits: -1
    });
    const snow = new THREE.MeshStandardMaterial({ color: '#edf5fd', roughness: 0.89, emissive: '#292f3a' });
    return { timber, lacquer, weave, celadon, porcelain, slate, tea, paper, paperUniforms, leaf, stalk, stem, snowLeaf, snow };
}
