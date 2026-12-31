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
