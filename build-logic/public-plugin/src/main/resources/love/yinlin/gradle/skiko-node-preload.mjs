import { registerHooks } from 'node:module';

// The browser build of Skiko disables Emscripten's Node file reader.
const defaultLoader = 'const awaitSkikoCore = loadSkikoWASM()';
const nodeLoader = 'const awaitSkikoCore = loadSkikoWASM({ wasmBinary: readSkikoWasm(new URL("./skiko.wasm", import.meta.url)) })';

registerHooks({
    load(url, context, nextLoad) {
        const result = nextLoad(url, context);
        if (!url.startsWith('file:') || !url.endsWith('/skiko.mjs')) return result;

        const source = Buffer.from(result.source).toString('utf8');
        if (!source.includes(defaultLoader) || !source.includes('var readAsync,readBinary;if (false)')) return result;

        return {
            ...result,
            source: `import { readFileSync as readSkikoWasm } from 'node:fs';\n${source.replace(defaultLoader, nodeLoader)}\nawait awaitSkiko;`,
        };
    },
});
