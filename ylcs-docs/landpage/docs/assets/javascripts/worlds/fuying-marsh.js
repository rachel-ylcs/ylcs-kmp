export function createMarshBanks(c, parent, waterY, time) {
    const { THREE, lowPower, flat, TAU } = c;
    const patches = [
        [-3.9, 2.5, 0.85, 8], [4.5, 2.14, 1.2, 12], [5.3, -1.7, 0.95, 10], [-5.1, -2.5, 1.2, 12],
        [-4.7, -6.6, 1.6, 10], [5.6, -8.2, 1.7, 13], [-2.9, -12.0, 1.85, 12], [6.4, -14.0, 2.0, 14],
        [-8.6, -17.0, 2.3, 13], [7.3, -21.0, 2.05, 14]
    ];
    const reeds = [];
    for (const [x, z, spread, count] of patches) {
        const amount = lowPower ? Math.ceil(count * 0.58) : count;
        for (let i = 0; i < amount; i++) {
            const a = (i + Math.random()) * TAU / amount;
            const r = Math.sqrt(Math.random()) * spread;
            const length = 0.84 + Math.random() * 1.32;
            reeds.push({ x: x + Math.cos(a) * r, z: z + Math.sin(a) * r * 0.63, a, length,
                lean: 0.06 + Math.random() * 0.24, phase: Math.random() * TAU, seedSize: 0.66 + Math.random() * 0.66 });
        }
    }

    const stalks = new THREE.InstancedMesh(new THREE.CylinderGeometry(0.012, 0.023, 1, 5), flat('#92966a'), reeds.length);
    const seedheads = new THREE.InstancedMesh(new THREE.CapsuleGeometry(0.064, 0.24, 3, 7), flat('#ffffff'), reeds.length);
    stalks.frustumCulled = false;
    seedheads.frustumCulled = false;
    stalks.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    seedheads.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    const colors = ['#563d35', '#705447', '#84654e', '#725758'].map(color => new THREE.Color(color));
    reeds.forEach((_, i) => seedheads.setColorAt(i, colors[i % colors.length]));
    parent.add(stalks, seedheads);

    const snags = [[-8.7, -7.6, 1.2, 0.3], [8.3, -10.7, 1.1, -1.3], [-5.9, -15.6, 0.8, 2.2], [5.9, -21.4, 0.78, 0.7]];
    const limbs = [
        [[0, -0.32, 0], [0.19, 1.17, 0.09], 0.19], [[0.19, 1.17, 0.09], [-0.03, 2.27, 0.19], 0.125],
        [[-0.03, 2.27, 0.19], [0.25, 3.02, 0.12], 0.08], [[0.25, 3.02, 0.12], [0.41, 3.34, 0.07], 0.043],
        [[0.16, 1.39, 0.11], [-0.68, 1.99, 0.26], 0.085], [[-0.68, 1.99, 0.26], [-1.19, 2.64, 0.14], 0.052],
        [[-0.71, 2.02, 0.25], [-1.38, 2.23, 0.08], 0.042], [[0.08, 1.82, 0.15], [0.83, 2.30, -0.09], 0.080],
        [[0.83, 2.30, -0.09], [1.24, 2.88, -0.22], 0.046], [[0.82, 2.30, -0.09], [1.54, 2.43, -0.04], 0.040],
        [[0.13, 0.68, 0.06], [-0.78, 0.91, -0.22], 0.067], [[-0.78, 0.91, -0.22], [-1.21, 1.22, -0.4], 0.038]
    ];
    const deadwood = new THREE.InstancedMesh(new THREE.CylinderGeometry(0.61, 1, 1, 6), flat('#ffffff'), snags.length * limbs.length);
    const pose = new THREE.Object3D();
    const up = new THREE.Vector3(0, 1, 0);
    const rise = new THREE.Vector3();
    const root = new THREE.Vector3();
    const tip = new THREE.Vector3();
    const wood = new THREE.Color('#27373c');
    const distanceTint = new THREE.Color('#535561');
    snags.forEach(([x, z, scale, angle], i) => {
        limbs.forEach(([a, b, radius], j) => {
            root.set(...a).multiplyScalar(scale).applyAxisAngle(up, angle);
            tip.set(...b).multiplyScalar(scale).applyAxisAngle(up, angle);
            rise.subVectors(tip, root);
            pose.position.copy(root).addScaledVector(rise, 0.5);
            pose.position.x += x;
            pose.position.y += waterY;
            pose.position.z += z;
            pose.scale.set(radius * scale, rise.length(), radius * scale);
            pose.quaternion.setFromUnitVectors(up, rise.normalize());
            pose.updateMatrix();
            deadwood.setMatrixAt(i * limbs.length + j, pose.matrix);
            deadwood.setColorAt(i * limbs.length + j, wood.clone().lerp(distanceTint, i * 0.16 + (j % 4) * 0.035));
        });
    });
    parent.add(deadwood);

    const mistGeometry = new THREE.PlaneGeometry(1, 1);
    const mistMaterial = new THREE.ShaderMaterial({
        transparent: true, depthWrite: false, toneMapped: false, uniforms: { uTime: time },
        vertexShader: `
            varying vec2 vUv;
            varying vec3 vWorld;
            void main() {
                vUv = uv;
                vec4 world = modelMatrix * vec4(position, 1.0);
                vWorld = world.xyz;
                gl_Position = projectionMatrix * viewMatrix * world;
            }
        `,
        fragmentShader: `
            uniform float uTime;
            varying vec2 vUv;
            varying vec3 vWorld;
            void main() {
                float drift = vWorld.x * 0.6 - uTime * 0.18 + vWorld.z * 0.29;
                float wave = sin(drift) * 0.13 + cos(drift * 2.37 + vWorld.z) * 0.07;
                float cloud = (vUv.y - 0.43 - wave) * 4.8;
                float spread = smoothstep(0.0, 0.24, vUv.x) * (1.0 - smoothstep(0.72, 1.0, vUv.x));
                float edge = smoothstep(0.0, 0.21, vUv.y) * (1.0 - smoothstep(0.77, 1.0, vUv.y));
                float alpha = exp(-cloud * cloud) * spread * edge * (0.065 + 0.065 * cos(drift * 0.82));
                gl_FragColor = vec4(vec3(0.32, 0.37, 0.41), alpha);
                #include <colorspace_fragment>
            }
        `
    });
    for (const [x, z, width, height] of [[2.7, -6.7, 16, 1.2], [-3.9, -12.3, 21, 1.9], [4.3, -18.5, 29, 2.25], [0, -24.6, 38, 2.9]]) {
        const mist = new THREE.Mesh(mistGeometry, mistMaterial);
        mist.position.set(x, waterY + height * 0.37, z);
        mist.scale.set(width, height, 1);
        mist.renderOrder = 1;
        parent.add(mist);
    }

    return (t, gust) => {
        reeds.forEach(({ x, z, a, length, lean, phase, seedSize }, i) => {
            const wave = Math.sin(t * 0.86 + phase) * (0.065 + 0.12 * gust);
            rise.set(Math.cos(a) * lean + wave, length, Math.sin(a) * lean + Math.sin(t * 0.62 + phase) * 0.072);
            pose.quaternion.setFromUnitVectors(up, tip.copy(rise).normalize());
            root.set(x, waterY - 0.16, z);
            pose.position.copy(root).addScaledVector(rise, 0.5);
            pose.scale.set(1, rise.length(), 1);
            pose.updateMatrix();
            stalks.setMatrixAt(i, pose.matrix);
            pose.position.copy(root).add(rise).addScaledVector(tip, -0.082);
            pose.scale.set(seedSize, 0.70 + seedSize * 0.35, seedSize);
            pose.updateMatrix();
            seedheads.setMatrixAt(i, pose.matrix);
        });
        stalks.instanceMatrix.needsUpdate = true;
        seedheads.instanceMatrix.needsUpdate = true;
    };
}
