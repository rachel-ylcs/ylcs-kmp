import { registerHooks } from 'node:module';
import { pathToFileURL } from 'node:url';

// Compose's Wasm runtime is staged beside the linked benchmark by the Compose plugin.
const skikoModule = new URL('./skiko.mjs', pathToFileURL(process.argv[1]));
const defaultLoader = 'const awaitSkikoCore = loadSkikoWASM()';
const nodeLoader = 'const awaitSkikoCore = loadSkikoWASM({ wasmBinary: readSkikoWasm(new URL("./skiko.wasm", import.meta.url)) })';

// Skiko disables its Node file reader in the browser distribution. Supply the bytes directly.
const hook = registerHooks({
    load(url, context, nextLoad) {
        const module = nextLoad(url, context);
        if (url !== skikoModule.href) return module;

        const source = Buffer.from(module.source).toString('utf8');
        if (!source.includes(defaultLoader)) {
            throw new Error(`Skiko's Wasm loader changed: ${url}`);
        }
        return {
            ...module,
            source: `import { readFileSync as readSkikoWasm } from 'node:fs';\n${source.replace(defaultLoader, nodeLoader)}`,
        };
    },
});

try {
    const skiko = await import(skikoModule.href);
    await skiko.awaitSkiko;
} finally {
    hook.deregister();
}
