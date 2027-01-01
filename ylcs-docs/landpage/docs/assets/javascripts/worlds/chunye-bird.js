export function createChunyeBird(c, parent) {
    const { THREE, group, blob } = c;
    const bird = group(parent, 0, 0, 0);
    bird.rotation.order = 'YZX';
    const chest = new THREE.Color('#fff6ec');
    const back = new THREE.Color('#a6acb5');
    const cap = new THREE.Color('#454251');
    const featherColor = new THREE.Color();
    const plumage = new THREE.MeshStandardMaterial({
        vertexColors: true, roughness: 0.82, side: THREE.DoubleSide, emissive: '#5d434d', emissiveIntensity: 0.16
    });
    const anatomy = [
        [-0.25, 0.002, 0.009, 0.013], [-0.18, 0.006, 0.040, 0.041],
        [-0.09, 0.008, 0.071, 0.069], [0.005, 0.005, 0.080, 0.078],
        [0.085, 0.025, 0.064, 0.065], [0.141, 0.049, 0.046, 0.049],
        [0.175, 0.058, 0.048, 0.046], [0.205, 0.058, 0.038, 0.040],
        [0.232, 0.048, 0.018, 0.025], [0.24, 0.045, 0.004, 0.010]
    ];
    const positions = [];
    const colors = [];
    const indices = [];
    const radial = 16;
    anatomy.forEach(([x, y, ry, rz], ring) => {
        for (let i = 0; i < radial; i++) {
            const angle = i * Math.PI * 2 / radial;
            const top = Math.cos(angle);
            positions.push(x, y + ry * top, rz * Math.sin(angle));
            const crown = THREE.MathUtils.smoothstep(x, 0.124, 0.178) * THREE.MathUtils.smoothstep(top, 0.12, 0.60);
            featherColor.copy(chest).lerp(back, THREE.MathUtils.smoothstep(top, -0.25, 0.94) * 0.84).lerp(cap, crown);
            colors.push(featherColor.r, featherColor.g, featherColor.b);
            if (ring === anatomy.length - 1) continue;
            const a = ring * radial + i;
            const b = ring * radial + (i + 1) % radial;
            indices.push(a, b, a + radial, b, b + radial, a + radial);
        }
    });
    const body = new THREE.BufferGeometry();
    body.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
    body.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));
    body.setIndex(indices);
    body.computeVertexNormals();
    bird.add(new THREE.Mesh(body, plumage));

    const beakMaterial = new THREE.MeshStandardMaterial({ color: '#a65440', roughness: 0.65 });
    const beak = new THREE.ConeGeometry(0.019, 0.088, 8);
    beak.rotateZ(-Math.PI / 2 + 0.12);
    beak.scale(1, 0.72, 0.84);
    beak.translate(0.272, 0.039, 0);
    bird.add(new THREE.Mesh(beak, beakMaterial));
    const eye = new THREE.MeshStandardMaterial({ color: '#211c29', roughness: 0.22 });
    for (const side of [-1, 1]) blob(bird, 0.203, 0.071, side * 0.039, 0.008, 0.009, 0.005, eye, 8);

    function wingSurface(shapes, colorAt, camber = 0) {
        const geometry = new THREE.ShapeGeometry(shapes, 8);
        const vertices = geometry.getAttribute('position');
        const tints = [];
        for (let i = 0; i < vertices.count; i++) {
            const chord = vertices.getX(i);
            const span = vertices.getY(i);
            vertices.setXYZ(i, chord, camber * (1 - chord * 2.8) * Math.sin(span * 7), span);
            colorAt(chord, span);
            tints.push(featherColor.r, featherColor.g, featherColor.b);
        }
        geometry.setAttribute('color', new THREE.Float32BufferAttribute(tints, 3));
        geometry.computeVertexNormals();
        return new THREE.Mesh(geometry, plumage);
    }

    const inner = new THREE.Shape();
    inner.moveTo(0.075, -0.015);
    inner.bezierCurveTo(0.133, 0.09, 0.142, 0.23, 0.075, 0.337);
    inner.quadraticCurveTo(-0.065, 0.353, -0.152, 0.308);
    inner.quadraticCurveTo(-0.218, 0.17, -0.155, 0.015);
    const outer = new THREE.Shape();
    outer.moveTo(0.073, -0.035);
    outer.bezierCurveTo(0.035, 0.094, -0.03, 0.233, -0.165, 0.361);
    outer.bezierCurveTo(-0.132, 0.23, -0.157, 0.078, -0.153, -0.024);
    outer.quadraticCurveTo(-0.109, -0.052, 0.073, -0.035);

    // Individual primaries form the scalloped trailing edge of the pointed wing.
    const primaries = Array.from({ length: 7 }, (_, i) => {
        const p = i / 6;
        const rootX = 0.024 - p * 0.076;
        const rootZ = p * 0.168;
        const tipX = -0.191 - p * 0.018;
        const tipZ = 0.043 + p * 0.254;
        const feather = new THREE.Shape();
        feather.moveTo(rootX, rootZ - 0.014);
        feather.quadraticCurveTo(tipX + 0.029, tipZ - 0.029, tipX, tipZ);
        feather.quadraticCurveTo(tipX + 0.032, tipZ + 0.033, rootX - 0.008, rootZ + 0.025);
        return feather;
    });
    const mainWing = wingSurface(inner, (x, z) => {
        featherColor.copy(chest).lerp(back, THREE.MathUtils.clamp(0.27 + x * 1.1 + z * 0.55, 0, 1));
    }, 0.026);
    const handWing = wingSurface(outer, (x, z) => {
        featherColor.copy(back).lerp(cap, THREE.MathUtils.smoothstep(z, 0.02, 0.31) * 0.70);
    }, 0.018);
    const tips = wingSurface(primaries, (x, z) => {
        featherColor.copy(back).lerp(cap, THREE.MathUtils.clamp(0.20 - x * 0.75 + z, 0, 0.72));
    });
    tips.position.y = -0.012;
    const wings = [-1, 1].map(side => {
        const shoulder = group(bird, 0, 0.025, side * 0.045);
        const span = group(shoulder, 0, 0, 0);
        span.scale.z = side;
        span.add(mainWing.clone());
        const wrist = group(span, 0, 0.023, 0.299);
        wrist.add(handWing.clone(), tips.clone());
        return { shoulder, wrist, side };
    });

    const tailOutline = new THREE.Shape();
    tailOutline.moveTo(0.015, -0.025);
    tailOutline.quadraticCurveTo(-0.101, -0.086, -0.228, -0.101);
    tailOutline.quadraticCurveTo(-0.205, -0.054, -0.095, 0);
    tailOutline.quadraticCurveTo(-0.205, 0.054, -0.228, 0.101);
    tailOutline.quadraticCurveTo(-0.101, 0.086, 0.015, 0.025);
    const tail = wingSurface(tailOutline, (x, z) => {
        featherColor.copy(chest).lerp(cap, THREE.MathUtils.smoothstep(Math.abs(z), 0.025, 0.101) * 0.68);
    }, 0.022);
    tail.position.set(-0.187, 0.006, 0);
    bird.add(tail);

    let orbit = 0.22;
    let beat = 0;
    let lift = 0;
    return {
        reset() { orbit = 0.22; beat = 0; lift = 0; },
        update(dt, boost) {
            const speed = 0.62 + boost * 0.36;
            orbit += dt * speed;
            const climb = (boost - lift) * 3.2;
            lift += climb * dt;
            beat += dt * (19.5 + lift * 12);
            const power = 0.37 + 0.63 * THREE.MathUtils.smoothstep(Math.sin(orbit * 2.4 - 0.4) + lift, -0.42, 0.46);
            const stroke = (Math.sin(beat) + 0.19 * Math.sin(beat * 2 + 0.55)) * power;
            const dx = 1.62 * Math.cos(orbit);
            const dz = -0.77 * Math.sin(orbit);
            const dy = 0.31 * Math.cos(orbit * 2 + 0.4) + climb * 0.65 / speed;
            bird.position.set(0.99 + 1.62 * Math.sin(orbit), 0.99 + 0.155 * Math.sin(orbit * 2 + 0.4) + lift * 0.65
                + Math.cos(beat - 0.45) * power * 0.023, 0.26 + 0.77 * Math.cos(orbit));
            bird.rotation.set(-0.23 - 0.12 * Math.sin(orbit) + stroke * 0.065, Math.atan2(-dz, dx),
                THREE.MathUtils.clamp(Math.atan2(dy, Math.hypot(dx, dz)), -0.46, 0.50));
            for (const { shoulder, wrist, side } of wings) {
                shoulder.rotation.x = -side * (0.11 + stroke * 0.79);
                shoulder.rotation.y = -side * (0.08 + Math.cos(beat) * 0.12 * power);
                wrist.rotation.x = Math.sin(beat - 0.96) * 0.40 * power;
                wrist.rotation.y = 0.16 + Math.max(0, -stroke) * 0.35;
            }
            tail.rotation.z = -0.08 + Math.cos(beat - 0.76) * power * 0.10;
            tail.rotation.x = -bird.rotation.x * 0.3;
        }
    };
}

export function createChunyeSwan(c, parent) {
    const { THREE, lowPower, add, group, blob, glow } = c;
    const root = group(parent, -1.45, -0.55, -0.35);
    const swan = group(root, 0, 0, 0);
    const ivory = new THREE.MeshStandardMaterial({ color: '#fff7ee', roughness: 0.81, envMapIntensity: 0.28 });
    const wood = new THREE.MeshStandardMaterial({ color: '#624839', roughness: 0.94 });
    const binding = new THREE.MeshStandardMaterial({ color: '#ab9071', roughness: 0.88 });
    const beak = new THREE.MeshStandardMaterial({ color: '#cd7c37', roughness: 0.62 });
    const dark = new THREE.MeshStandardMaterial({ color: '#34282b', roughness: 0.38 });

    add(new THREE.Mesh(new THREE.CylinderGeometry(0.026, 0.038, 1.98, 12), wood), root, 0, -1.02, 0);
    const wrap = new THREE.TorusGeometry(0.028, 0.005, 6, 14);
    for (let i = 0; i < 4; i++) {
        add(new THREE.Mesh(wrap, binding), root, 0, -0.24 + 0.012 * i, 0).rotation.x = Math.PI / 2;
    }

    const body = blob(swan, -0.015, 0.03, 0, 0.47, 0.285, 0.255, ivory, 28);
    body.rotation.z = 0.09;
    const neckPath = new THREE.CatmullRomCurve3([
        new THREE.Vector3(0.24, 0.08, 0.012), new THREE.Vector3(0.42, 0.24, 0.026),
        new THREE.Vector3(0.49, 0.46, 0.043), new THREE.Vector3(0.42, 0.68, 0.056),
        new THREE.Vector3(0.28, 0.83, 0.065), new THREE.Vector3(0.13, 0.855, 0.072)
    ]);
    const neckRows = lowPower ? 20 : 32;
    const neckSides = lowPower ? 10 : 16;
    const neck = new THREE.TubeGeometry(neckPath, neckRows, 0.1, neckSides, false);
    const vertices = neck.getAttribute('position');
    const vertex = new THREE.Vector3();
    for (let row = 0; row <= neckRows; row++) {
        const t = row / neckRows;
        const center = neckPath.getPointAt(t);
        const taper = 0.62 + 0.97 * (1 - t) ** 3;
        for (let side = 0; side <= neckSides; side++) {
            const index = row * (neckSides + 1) + side;
            vertex.fromBufferAttribute(vertices, index).sub(center).multiplyScalar(taper).add(center);
            vertices.setXYZ(index, vertex.x, vertex.y, vertex.z);
        }
    }
    neck.computeVertexNormals();
    swan.add(new THREE.Mesh(neck, ivory));
    blob(swan, 0.083, 0.857, 0.072, 0.117, 0.083, 0.074, ivory, 22);
    const bill = add(new THREE.Mesh(new THREE.ConeGeometry(0.048, 0.16, 16), beak), swan, -0.065, 0.832, 0.072);
    bill.rotation.z = 1.71;
    bill.scale.set(0.62, 1, 0.8);
    blob(swan, -0.002, 0.842, 0.072, 0.033, 0.034, 0.045, dark, 14);
    for (const side of [-1, 1]) {
        blob(swan, 0.043, 0.879, 0.072 + side * 0.068, 0.015, 0.016, 0.007, dark, 10);
        blob(swan, 0.04, 0.885, 0.072 + side * 0.074, 0.004, 0.004, 0.003, ivory, 8);
    }

    const featherGeometry = new THREE.SphereGeometry(1, lowPower ? 10 : 14, 12);
    const featherVertices = featherGeometry.getAttribute('position');
    for (let i = 0; i < featherVertices.count; i++) {
        const y = featherVertices.getY(i);
        const t = (y + 1) * 0.5;
        featherVertices.setXYZ(i, featherVertices.getX(i) * (0.68 + 0.32 * (1 - t)), t,
            featherVertices.getZ(i) + 0.36 * Math.sin(Math.PI * t));
    }
    featherGeometry.computeVertexNormals();
    const featherMaterial = ivory.clone();
    featherMaterial.color.set('#ffffff');
    const pose = new THREE.Object3D();
    const tint = new THREE.Color();
    function wing(x, y, z, tilt, scale) {
        const pivot = group(swan, x, y, z);
        pivot.rotation.z = tilt;
        pivot.scale.setScalar(scale);
        const primaryCount = 8;
        const covertCount = 7;
        const feathers = new THREE.InstancedMesh(featherGeometry, featherMaterial, primaryCount + covertCount);
        for (let i = 0; i < primaryCount + covertCount; i++) {
            const primary = i < primaryCount;
            const t = primary ? i / (primaryCount - 1) : (i - primaryCount) / (covertCount - 1);
            pose.position.set(0.14 - t * 0.35, primary ? 0.06 - t * 0.23 : -0.065 - t * 0.12, (primary ? 0 : 0.055) - t * 0.034);
            pose.rotation.set(-0.13 + t * 0.18, 0.04, 0.22 + t * 1.07);
            pose.scale.set(primary ? 0.084 : 0.076, primary ? 0.63 - t * 0.16 : 0.29 - t * 0.07, primary ? 0.032 : 0.04);
            pose.updateMatrix();
            feathers.setMatrixAt(i, pose.matrix);
            feathers.setColorAt(i, tint.set(primary ? '#f7eee7' : '#fff8ee').multiplyScalar(1 - 0.13 * t));
        }
        feathers.instanceMatrix.needsUpdate = true;
        feathers.instanceColor.needsUpdate = true;
        pivot.add(feathers);
        return pivot;
    }
    wing(0.04, 0.075, -0.14, -0.31, 0.81);
    const frontWing = wing(0.02, 0.06, 0.17, 0.42, 1);
    for (let i = 0; i < 4; i++) {
        const tail = add(new THREE.Mesh(featherGeometry, ivory), swan, -0.34, 0.06 + i * 0.036, -0.09 + i * 0.051);
        tail.rotation.z = 0.97 + i * 0.14;
        tail.scale.set(0.086, 0.32 + i * 0.019, 0.05);
    }

    const light = glow(swan, 0xffe0ea, 2.0, 0.14, 0, 0.1, -0.15);
    return {
        update(time, pulse, enter) {
            swan.position.y = Math.sin(time * 0.6 + 1) * 0.022;
            swan.rotation.z = Math.sin(time * 0.4) * 0.026;
            frontWing.rotation.z = 0.42 + Math.sin(time * 0.8) * 0.055 + pulse * 0.19;
            light.material.opacity = (0.12 + pulse * 0.26 + Math.sin(time * 1.2) * 0.025) * (0.4 + 0.6 * enter);
            light.scale.setScalar(2.0 + pulse * 0.8);
        }
    };
}
