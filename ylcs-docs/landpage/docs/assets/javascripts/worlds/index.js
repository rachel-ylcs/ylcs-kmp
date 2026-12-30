import { createCommon } from './common.js';
import { createBixiWorld } from './bixi.js';
import { createLiuliWorld } from './liuli.js';
import { createChunyeWorld } from './chunye.js';
import { createFuyingWorld } from './fuying.js';
import { createWutixueWorld } from './wutixue.js';
import { createBulaomengWorld } from './bulaomeng.js';

export function createWorlds(ctx) {
    const c = createCommon(ctx);
    return [
        createBixiWorld(c),
        createLiuliWorld(c),
        createChunyeWorld(c),
        createFuyingWorld(c),
        createWutixueWorld(c),
        createBulaomengWorld(c)
    ];
}
