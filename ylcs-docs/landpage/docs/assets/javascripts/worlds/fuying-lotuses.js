export function createMarshLotuses(c, parent, waterY, padGeometry, padTexture) {
    const { THREE, lowPower, TAU, petalGeometry } = c;
    const positions = [];
    const colors = [];
    const ivory = new THREE.Color('#fffdf4');
    const base = new THREE.Color('#7e9a9a');
    const tint = new THREE.Color();
    const point = new THREE.Vector3();
    const bend = new THREE.Vector3(1, 0, 0);
    const turn = new THREE.Vector3(0, 1, 0);

    function append(geometry, colorAt, transform) {
        const vertices = geometry.getAttribute('position');
        const indices = geometry.getIndex();
        const count = indices ? indices.count : vertices.count;
        for (let i = 0; i < count; i++) {
            point.fromBufferAttribute(vertices, indices ? indices.getX(i) : i);
            colorAt(point);
            transform(point);
            positions.push(point.x, point.y, point.z);
            colors.push(tint.r, tint.g, tint.b);
        }
        geometry.dispose();
    }

    for (const [count, length, width, tilt, stagger] of [[8, 0.93, 0.32, 1.08, 0], [6, 0.73, 0.23, 0.69, 0.28], [5, 0.46, 0.16, 0.38, 0.41]]) {
        for (let i = 0; i < count; i++) {
            const azimuth = i * TAU / count + stagger;
            const angle = tilt + Math.sin(i * 2.38 + count) * 0.16;
            append(petalGeometry(length, width, 1), p => {
                tint.copy(base).lerp(ivory, THREE.MathUtils.smoothstep(p.y, 0.03, length * 0.64));
                tint.multiplyScalar(0.90 + 0.10 * Math.sin(i * 2.39 + stagger + p.y));
            }, p => {
                p.z = Math.sin(p.y / length * Math.PI) * 0.12 - p.x * p.x * 0.7;
                p.applyAxisAngle(bend, angle).applyAxisAngle(turn, azimuth);
            });
        }
    }
    const heart = new THREE.SphereGeometry(0.15, 9, 6);
    append(heart, p => tint.set(p.y > 0.045 ? '#e7ca85' : '#a59c62'), p => { p.y = p.y * 0.65 + 0.165; });
    const stem = new THREE.CylinderGeometry(0.019, 0.028, 0.64, 5);
    append(stem, () => tint.set('#436253'), p => { p.x += p.y * 0.12; p.y -= 0.30; });
    const blossomGeometry = new THREE.BufferGeometry();
    blossomGeometry.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
    blossomGeometry.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));

    const colonies = [
        [-1.74, 1.07, 0.57, 0.55, 2], [2.16, 0.67, 0.65, 0.75, 2],
        [-0.87, -2.46, 0.74, 0.55, 2], [1.72, -2.18, 0.62, 0.54, 2]
    ];
    const flowers = [];
    let seed = 61003;
    const random = () => {
        seed = (Math.imul(seed, 1664525) + 1013904223) >>> 0;
        return seed / 4294967296;
    };
    for (const [cx, cz, width, depth, count] of colonies) {
        const amount = lowPower ? Math.ceil(count * 0.58) : count;
        for (let i = 0; i < amount; i++) {
            const angle = (i + random() * 0.76) * TAU / amount;
            const radius = 0.23 + 0.77 * Math.sqrt(random());
            const x = cx + Math.cos(angle) * radius * width;
            const z = cz + Math.sin(angle) * radius * depth;
            const size = (z > 0 ? 0.31 : 0.24) + random() * 0.16;
            flowers.push({ x, z, size, angle, phase: random() * TAU,
                upright: 0.76 + random() * 0.61, tilt: (random() - 0.5) * 0.32 });
        }
    }

    const blossoms = new THREE.InstancedMesh(blossomGeometry, new THREE.MeshBasicMaterial({
        vertexColors: true, side: THREE.DoubleSide, toneMapped: false, fog: false
    }), flowers.length);
    const pads = new THREE.InstancedMesh(padGeometry, new THREE.MeshBasicMaterial({
        map: padTexture, side: THREE.DoubleSide, toneMapped: false, fog: false
    }), flowers.length);
    blossoms.frustumCulled = false;
    pads.frustumCulled = false;
    blossoms.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    parent.add(pads, blossoms);

    const pose = new THREE.Object3D();
    pose.rotation.order = 'YXZ';
    const close = new THREE.Color('#edeae0');
    const distant = new THREE.Color('#77949c');
    const leaf = new THREE.Color('#426858');
    const hazyLeaf = new THREE.Color('#274349');
    flowers.forEach(({ x, z, angle, size }, i) => {
        const haze = 1 - THREE.MathUtils.smoothstep(z, -3.2, 2);
        blossoms.setColorAt(i, tint.copy(close).lerp(distant, haze * 0.77).multiplyScalar(0.83 + random() * 0.18));
        pads.setColorAt(i, tint.copy(leaf).lerp(hazyLeaf, haze).multiplyScalar(0.67 + random() * 0.36));
        pose.position.set(x + Math.cos(angle) * size * 0.65, waterY + 0.018, z + Math.sin(angle) * size * 0.7);
        pose.rotation.set(-Math.PI / 2, 0, angle);
        pose.scale.set(size * 1.32, size * (1.02 + random() * 0.44), 1);
        pose.updateMatrix();
        pads.setMatrixAt(i, pose.matrix);
    });
    pads.instanceMatrix.needsUpdate = true;

    return {
        update(time, ripple) {
            flowers.forEach(({ x, z, size, angle, phase, upright, tilt }, i) => {
                const sway = Math.sin(time * 0.78 + phase) * (0.07 + ripple * 0.065);
                pose.position.set(x, waterY + size * upright * 0.52 + Math.sin(time * 0.58 + phase) * 0.025, z);
                pose.rotation.set(tilt + sway, angle, sway * 0.78);
                pose.scale.set(size, size * upright, size);
                pose.updateMatrix();
                blossoms.setMatrixAt(i, pose.matrix);
            });
            blossoms.instanceMatrix.needsUpdate = true;
        }
    };
}
