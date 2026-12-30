export function createPorcelainPagoda(THREE) {
    const tower = new THREE.Group();
    const sides = 8;
    const step = 2 * Math.PI / sides;
    const floorHeight = 0.57;
    const ceramic = new THREE.MeshPhongMaterial({ color: '#c2cdce', emissive: '#465764', shininess: 26, flatShading: true });
    const glazed = new THREE.MeshPhongMaterial({ color: '#3b6268', emissive: '#203944', specular: '#899b96', shininess: 29, side: THREE.DoubleSide });
    const base = new THREE.MeshPhongMaterial({ color: '#5e747e', emissive: '#354b56', flatShading: true });
    const bronze = new THREE.MeshPhongMaterial({ color: '#9b7150', emissive: '#54432f', shininess: 30 });
    const recess = new THREE.MeshBasicMaterial({ color: '#283f4c' });
    const lit = new THREE.MeshBasicMaterial({ color: '#ddb681' });
    const eaveLights = new THREE.MeshBasicMaterial({ color: '#aa8764' });
    const ring = new THREE.CylinderGeometry(1, 1, 1, sides);

    function put(geometry, material, y, radius, height = 1) {
        const mesh = new THREE.Mesh(geometry, material);
        mesh.position.y = y;
        mesh.scale.set(radius, height, radius);
        tower.add(mesh);
        return mesh;
    }

    function roofGeometry() {
        const profile = [[0.53, 0.29, 0], [0.68, 0.14, 0.018], [0.87, 0.041, 0.055], [1.06, 0, 0.13], [1.10, -0.036, 0.125]];
        const positions = [];
        const indices = [];
        const edgeSteps = 6;
        const rowSize = sides * edgeSteps;
        for (const [radius, height, curl] of profile) {
            for (let n = 0; n < rowSize; n++) {
                const face = Math.floor(n / edgeSteps);
                const p = (n % edgeSteps) / edgeSteps;
                const x = THREE.MathUtils.lerp(Math.sin(face * step), Math.sin((face + 1) * step), p);
                const z = THREE.MathUtils.lerp(Math.cos(face * step), Math.cos((face + 1) * step), p);
                positions.push(x * radius, height + curl * (1 - 4 * p * (1 - p)), z * radius);
            }
        }
        for (let row = 0; row < profile.length - 1; row++) {
            for (let n = 0; n < rowSize; n++) {
                const a = row * rowSize + n;
                const b = row * rowSize + (n + 1) % rowSize;
                indices.push(a, b, a + rowSize, b, b + rowSize, a + rowSize);
            }
        }
        const roof = new THREE.BufferGeometry();
        roof.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
        roof.setIndex(indices);
        roof.computeVertexNormals();
        return roof;
    }

    const arch = new THREE.Shape();
    arch.moveTo(-0.5, 0);
    arch.lineTo(0.5, 0);
    arch.lineTo(0.5, 0.57);
    arch.absellipse(0, 0.57, 0.5, 0.43, 0, Math.PI, false, 0);
    arch.lineTo(-0.5, 0);
    const archGeometry = new THREE.ShapeGeometry(arch, 8);
    const trim = [];
    const shade = [];
    const interior = [];
    const bells = [];
    const roof = roofGeometry();
    const rootRadius = 1.04;

    put(ring, base, 0.085, 1.29, 0.17);
    put(ring, ceramic, 0.185, 1.19, 0.07);
    put(ring, base, 0.24, 1.12, 0.05);
    for (let floor = 0; floor < 9; floor++) {
        const y = 0.27 + floor * floorHeight;
        const radius = rootRadius - floor * 0.061;
        const sill = y + 0.055;
        put(ring, ceramic, y + 0.21, radius * 0.88, 0.42);
        put(ring, base, y + 0.043, radius * 0.96, 0.066);
        put(ring, bronze, y + 0.40, radius * 0.93, 0.037);
        put(roof, glazed, y + 0.43, radius, 0.75);

        for (let face = 0; face < sides; face++) {
            const angle = (face + 0.5) * step;
            const wall = radius * 0.88 * Math.cos(step / 2);
            const height = floor === 0 ? 0.34 : 0.29;
            trim.push([angle, wall + 0.007, sill, radius * 0.48, height]);
            shade.push([angle, wall + 0.012, sill + 0.008, radius * 0.36, height - 0.037]);
            if ((floor + face) % 2 === 0 || floor === 0) {
                interior.push([angle, wall + 0.017, sill + 0.018, radius * 0.21, height - 0.081]);
            }
            bells.push([face * step, radius * 1.015, y + 0.447, 0.029, 0.057]);
        }
    }

    function placeDetails(geometry, material, placements) {
        const mesh = new THREE.InstancedMesh(geometry, material, placements.length);
        const pose = new THREE.Object3D();
        placements.forEach(([angle, radius, y, width, height], index) => {
            pose.rotation.y = angle;
            pose.position.set(Math.sin(angle) * radius, y, Math.cos(angle) * radius);
            pose.scale.set(width, height, width);
            pose.updateMatrix();
            mesh.setMatrixAt(index, pose.matrix);
        });
        tower.add(mesh);
    }

    placeDetails(archGeometry, bronze, trim);
    placeDetails(archGeometry, recess, shade);
    placeDetails(archGeometry, lit, interior);
    placeDetails(new THREE.ConeGeometry(1, 1, 5), eaveLights, bells);

    const spire = 0.27 + 8 * floorHeight + 0.59;
    put(new THREE.CylinderGeometry(0.038, 0.07, 1, sides), bronze, spire + 0.36, 1, 0.75);
    for (let ring = 0; ring < 9; ring++) {
        put(new THREE.CylinderGeometry(1, 1.1, 1, 12), bronze, spire + 0.06 + ring * 0.065, 0.15 - ring * 0.011, 0.023);
    }
    const chainPoints = [];
    for (let face = 0; face < sides; face++) {
        const angle = face * step;
        function anchor(radius, y) {
            return new THREE.Vector3(Math.sin(angle) * radius, y, Math.cos(angle) * radius);
        }
        chainPoints.push(anchor(0.05, spire + 0.42), anchor(0.29, spire + 0.04),
            anchor(0.29, spire + 0.04), anchor(0.54, spire - 0.11));
    }
    const chains = new THREE.BufferGeometry().setFromPoints(chainPoints);
    tower.add(new THREE.LineSegments(chains, new THREE.LineBasicMaterial({ color: '#786e69' })));
    put(new THREE.SphereGeometry(1, 12, 8), eaveLights, spire + 0.71, 0.073, 0.084);
    return { tower, height: spire + 0.8 };
}
