const laneOrder = [0, 2, 1, 3];
const laneColors = ['#ffd47d', '#ff9ed2', '#a8d3ff', '#e7b6ff'];
const fallTime = 1.25;
const noteDepth = 0.16;
const beatInterval = 0.58;
const firstHit = fallTime + 0.08;
const judgementTime = 0.2;

export function createRhythmPreview(canvas) {
    const ctx = canvas?.getContext('2d');
    if (!ctx) return null;

    let width = 0;
    let height = 0;
    let elapsed = 0;

    function resize() {
        width = canvas.clientWidth;
        height = canvas.clientHeight;
        if (!width || !height) return;
        const pixelRatio = Math.min(window.devicePixelRatio || 1, 2);
        canvas.width = Math.round(width * pixelRatio);
        canvas.height = Math.round(height * pixelRatio);
        ctx.setTransform(pixelRatio, 0, 0, pixelRatio, 0, 0);
    }

    function draw() {
        if (!width || !height) return;
        ctx.clearRect(0, 0, width, height);

        const startY = height * 0.1;
        const hitY = height * 0.81;
        const trackBottom = height * 0.92;
        const startWidth = width * 0.26;
        const hitWidth = width * 0.78;
        const farScale = startWidth / hitWidth;
        const projectY = (depth) => {
            const screenDepth = farScale * depth / (1 - (1 - farScale) * depth);
            return startY + (hitY - startY) * screenDepth;
        };
        const laneX = (edge, y) => {
            const screenDepth = (y - startY) / (hitY - startY);
            const trackWidth = startWidth + (hitWidth - startWidth) * screenDepth;
            return width * 0.5 + (edge / laneOrder.length - 0.5) * trackWidth;
        };

        ctx.fillStyle = 'rgba(14, 12, 34, .81)';
        ctx.beginPath();
        ctx.moveTo(laneX(0, startY), startY);
        ctx.lineTo(laneX(laneOrder.length, startY), startY);
        ctx.lineTo(laneX(laneOrder.length, trackBottom), trackBottom);
        ctx.lineTo(laneX(0, trackBottom), trackBottom);
        ctx.closePath();
        ctx.fill();

        ctx.strokeStyle = 'rgba(242, 216, 255, .55)';
        ctx.lineWidth = 1;
        ctx.beginPath();
        for (let edge = 0; edge <= laneOrder.length; edge++) {
            ctx.moveTo(laneX(edge, startY), startY);
            ctx.lineTo(laneX(edge, trackBottom), trackBottom);
        }
        ctx.stroke();
        ctx.strokeStyle = '#ffc6eb';
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.moveTo(laneX(0, hitY), hitY);
        ctx.lineTo(laneX(laneOrder.length, hitY), hitY);
        ctx.stroke();

        const beatTime = elapsed - firstHit;
        const lastBeat = Math.floor(beatTime / beatInterval);
        const nextBeat = Math.max(0, lastBeat + 1);
        const lastVisibleBeat = Math.floor((beatTime + fallTime) / beatInterval);
        for (let beat = nextBeat; beat <= lastVisibleBeat; beat++) {
            const lane = laneOrder[beat % laneOrder.length];
            const depth = 1 - (beat * beatInterval - beatTime) / fallTime;
            const farY = projectY(Math.max(0, depth - noteDepth));
            const nearY = projectY(depth);
            const leftEdge = lane + 0.13;
            const rightEdge = lane + 0.87;
            ctx.fillStyle = laneColors[lane];
            ctx.beginPath();
            ctx.moveTo(laneX(leftEdge, farY), farY);
            ctx.lineTo(laneX(rightEdge, farY), farY);
            ctx.lineTo(laneX(rightEdge, nearY), nearY);
            ctx.lineTo(laneX(leftEdge, nearY), nearY);
            ctx.closePath();
            ctx.fill();
        }

        if (lastBeat >= 0 && beatTime - lastBeat * beatInterval < judgementTime) {
            const lane = laneOrder[lastBeat % laneOrder.length];
            const left = laneX(lane + 0.11, hitY);
            const right = laneX(lane + 0.89, hitY);
            ctx.fillStyle = '#fff1cd';
            ctx.fillRect(left, hitY - 2, right - left, 4);
            ctx.font = '700 9px Georgia, serif';
            ctx.textAlign = 'center';
            ctx.fillText('PERFECT', (left + right) * 0.5, hitY - 8);
        }
    }

    new ResizeObserver(resize).observe(canvas);
    return {
        reset() {
            elapsed = 0;
            resize();
            draw();
        },

        update(dt) {
            elapsed += dt;
            draw();
        }
    };
}
