export function makeLiuliFracture(makeTexture, lowPower) {
    const size = lowPower ? 512 : 1024;
    let seed = 179;
    const random = () => {
        seed = (Math.imul(1664525, seed) + 1013904223) >>> 0;
        return seed / 4294967296;
    };

    // Keep small fragments near the impact and larger plates toward the edges.
    const sites = [];
    const columns = 23;
    const rows = 19;
    for (let y = 0; y < rows; y++) {
        for (let x = 0; x < columns; x++) {
            sites.push([(x + 0.12 + random() * 0.76) / columns, (y + 0.12 + random() * 0.76) / rows]);
        }
    }
    for (let i = 0; i < 38; i++) {
        const angle = random() * Math.PI * 2;
        const radius = 0.022 + random() * 0.23;
        sites.push([0.5 + Math.cos(angle) * radius, 0.5 + Math.sin(angle) * radius]);
    }

    return makeTexture(size, size, (ctx, w, h) => {
        // RG stores the tilt of each face. B stores the bevel and hairline.
        ctx.fillStyle = 'rgb(128,128,0)';
        ctx.fillRect(0, 0, w, h);
        const paths = sites.map(([x, y], index) => {
            let cell = [[0, 0], [1, 0], [1, 1], [0, 1]];
            sites.forEach(([otherX, otherY], otherIndex) => {
                if (index === otherIndex) return;
                const dx = otherX - x;
                const dy = otherY - y;
                const midX = (x + otherX) * 0.5;
                const midY = (y + otherY) * 0.5;
                const clipped = [];
                let previous = cell[cell.length - 1];
                let last = (previous[0] - midX) * dx + (previous[1] - midY) * dy;
                for (const point of cell) {
                    const distance = (point[0] - midX) * dx + (point[1] - midY) * dy;
                    if ((last > 0) !== (distance > 0)) {
                        const t = last / (last - distance);
                        clipped.push([previous[0] + (point[0] - previous[0]) * t, previous[1] + (point[1] - previous[1]) * t]);
                    }
                    if (distance <= 0) clipped.push(point);
                    previous = point;
                    last = distance;
                }
                cell = clipped;
            });
            const path = new Path2D();
            cell.forEach(([px, py], i) => {
                if (i === 0) path.moveTo(px * w, (1 - py) * h);
                else path.lineTo(px * w, (1 - py) * h);
            });
            path.closePath();
            const tiltX = Math.round(25 + random() * 205);
            const tiltY = Math.round(25 + random() * 205);
            ctx.fillStyle = `rgb(${tiltX},${tiltY},0)`;
            ctx.fill(path);
            return path;
        });
        ctx.globalCompositeOperation = 'lighter';
        ctx.lineJoin = 'round';
        ctx.strokeStyle = 'rgb(0,0,30)';
        ctx.lineWidth = w * 0.004;
        paths.forEach(path => ctx.stroke(path));
        ctx.strokeStyle = 'rgb(0,0,95)';
        ctx.lineWidth = w * 0.0020;
        paths.forEach(path => ctx.stroke(path));
    }, { srgb: false });
}

export function makeLiuliFractureMask(THREE, lowPower, figures) {
    const target = new THREE.WebGLRenderTarget(1, 1, { depthBuffer: false });
    const scene = new THREE.Scene();
    scene.background = new THREE.Color(0);
    const size = new THREE.Vector2();
    const silhouettes = figures.flatMap(figure => figure.group.children).map(source => {
        // Share the figure's animated silhouette, including its vertex deformation.
        const material = new THREE.ShaderMaterial({
            defines: source.material.defines,
            uniforms: source.material.uniforms,
            vertexShader: source.material.vertexShader,
            fragmentShader: `
                uniform sampler2D uMap;
                varying vec2 vUv;
                void main() {
                    float alpha = smoothstep(0.012, 0.22, texture2D(uMap, vUv).a);
                    gl_FragColor = vec4(1.0, 1.0, 1.0, alpha);
                }
            `,
            side: source.material.side,
            transparent: true,
            depthTest: false,
            depthWrite: false
        });
        const mesh = new THREE.Mesh(source.geometry, material);
        mesh.matrixAutoUpdate = false;
        mesh.frustumCulled = false;
        scene.add(mesh);
        return { source, mesh };
    });

    return {
        texture: target.texture,
        render(camera, renderer) {
            renderer.getSize(size).multiplyScalar(lowPower ? 0.55 : 0.75).floor();
            target.setSize(Math.max(1, size.x), Math.max(1, size.y));
            for (const { source, mesh } of silhouettes) {
                source.updateWorldMatrix(true, false);
                mesh.matrix.copy(source.matrixWorld);
                mesh.matrixWorldNeedsUpdate = true;
            }
            const previousTarget = renderer.getRenderTarget();
            renderer.setRenderTarget(target);
            renderer.render(scene, camera);
            renderer.setRenderTarget(previousTarget);
        }
    };
}
