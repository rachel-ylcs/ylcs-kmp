export function lotusPetalGeometry(THREE, length, width, rows, columns, curl = 0.14) {
    const positions = [];
    const uvs = [];
    const indices = [];
    for (let row = 0; row <= rows; row++) {
        const t = row / rows;
        const fullness = Math.pow(Math.sin(Math.PI * Math.pow(t, 1.16)), 0.85);
        const halfWidth = width * (0.008 + 0.075 * (1 - t) + 0.69 * fullness);
        const centerBend = length * (curl * t * t - 0.13 * t ** 5);
        for (let col = 0; col <= columns; col++) {
            const u = col / columns;
            const across = 2 * u - 1;
            const edge = across * across;
            const ripple = Math.sin(t * 15 + across * 3) * edge * fullness;
            positions.push(
                across * halfWidth + width * 0.055 * Math.sin(t * Math.PI) * t,
                length * t - width * edge * fullness * 0.055,
                centerBend - width * fullness * (0.24 * edge + 0.06 * Math.abs(across)) + width * 0.026 * ripple
            );
            uvs.push(u, t);
            if (row < rows && col < columns) {
                const a = row * (columns + 1) + col;
                const b = a + columns + 1;
                indices.push(a, a + 1, b, a + 1, b + 1, b);
            }
        }
    }
    const geometry = new THREE.BufferGeometry();
    geometry.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
    geometry.setAttribute('uv', new THREE.Float32BufferAttribute(uvs, 2));
    geometry.setIndex(indices);
    geometry.computeVertexNormals();
    return geometry;
}

export function lotusPetalMaterial({ THREE, lowPower, makeTexture }) {
    const size = lowPower ? 128 : 256;
    const texture = makeTexture(size, size * 2, (ctx, w, h) => {
        const gradient = ctx.createLinearGradient(0, h, 0, 0);
        gradient.addColorStop(0, '#848d79');
        gradient.addColorStop(0.16, '#c4c5a8');
        gradient.addColorStop(0.43, '#eee9d8');
        gradient.addColorStop(0.8, '#fffcf4');
        gradient.addColorStop(1, '#e8ede5');
        ctx.fillStyle = gradient;
        ctx.fillRect(0, 0, w, h);

        const edge = ctx.createLinearGradient(0, 0, w, 0);
        edge.addColorStop(0, 'rgba(157,166,151,.32)');
        edge.addColorStop(0.24, 'rgba(157,166,151,0)');
        edge.addColorStop(0.75, 'rgba(172,157,144,0)');
        edge.addColorStop(1, 'rgba(172,157,144,.24)');
        ctx.fillStyle = edge;
        ctx.fillRect(0, 0, w, h);

        const veins = ctx.createLinearGradient(0, h, 0, 0);
        veins.addColorStop(0, 'rgba(120,123,89,.26)');
        veins.addColorStop(0.52, 'rgba(148,139,115,.14)');
        veins.addColorStop(1, 'rgba(148,139,115,0)');
        ctx.strokeStyle = veins;
        ctx.lineWidth = w * 0.005;
        for (let i = -6; i <= 6; i++) {
            const offset = i * w / 15;
            ctx.beginPath();
            ctx.moveTo(w * 0.5 + offset * 0.36, h);
            ctx.bezierCurveTo(w * 0.5 + offset * 0.8, h * 0.68, w * 0.5 + offset, h * 0.38,
                w * 0.5 + offset * 0.78, h * (0.04 + Math.abs(i) * 0.037));
            ctx.stroke();
        }
    });
    return new THREE.MeshStandardMaterial({
        map: texture, emissiveMap: texture, emissive: '#ffffff', emissiveIntensity: 0.45,
        roughness: 0.78, envMapIntensity: 0.28, side: THREE.DoubleSide
    });
}

export function addLotusStamens({ THREE, lowPower, TAU }, parent) {
    const count = lowPower ? 28 : 44;
    const filaments = new THREE.InstancedMesh(new THREE.CylinderGeometry(0.006, 0.004, 1, 5),
        new THREE.MeshStandardMaterial({ color: '#e7c487', emissive: '#a8752c', emissiveIntensity: 0.26, roughness: 0.8 }), count);
    const anthers = new THREE.InstancedMesh(new THREE.SphereGeometry(1, 7, 5),
        new THREE.MeshStandardMaterial({ color: '#eabf65', emissive: '#b37b32', emissiveIntensity: 0.32, roughness: 0.7 }), count);
    const pose = new THREE.Object3D();
    for (let i = 0; i < count; i++) {
        const ring = i % 2;
        const angle = 2 * i * TAU / count + ring * 0.24;
        const x = Math.cos(angle);
        const z = Math.sin(angle);
        const radius = 0.126 + ring * 0.032;
        const height = 0.11 + 0.045 * Math.sin(i * 2.4) ** 2;
        pose.position.set(x * radius, 0.19 + height * 0.5, z * radius);
        pose.rotation.set(z * 0.26, 0, -x * 0.26);
        pose.scale.set(1, height, 1);
        pose.updateMatrix();
        filaments.setMatrixAt(i, pose.matrix);
        pose.position.set(x * (radius + height * 0.13), 0.19 + height, z * (radius + height * 0.13));
        pose.scale.set(0.012, 0.023, 0.012);
        pose.updateMatrix();
        anthers.setMatrixAt(i, pose.matrix);
    }
    filaments.instanceMatrix.needsUpdate = true;
    anthers.instanceMatrix.needsUpdate = true;
    parent.add(filaments, anthers);
}

export function createMarshLotuses(c, parent, waterY, padGeometry, padTexture) {
    const { THREE, lowPower, TAU } = c;
    const positions = [];
    const colors = [];
    const ivory = new THREE.Color('#fffdf4');
    const base = new THREE.Color('#89978c');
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
            append(lotusPetalGeometry(THREE, length, width, lowPower ? 7 : 11, 4, 0.24), p => {
                tint.copy(base).lerp(ivory, THREE.MathUtils.smoothstep(p.y, 0.03, length * 0.78));
                tint.multiplyScalar(0.88 + 0.10 * Math.sin(i * 2.39 + stagger + p.y) + 0.09 * (1 - Math.abs(p.x) / width));
            }, p => {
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
