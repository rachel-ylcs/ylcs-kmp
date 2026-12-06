import { execFileSync } from 'node:child_process';
import { resolve } from 'node:path';
import { getNode, hvigor } from '@ohos/hvigor';
import { hapTasks } from '@ohos/hvigor-ohos-plugin';

if (process.env.RACHEL_HARMONY_PREPARED !== 'true') {
    const entry = getNode(__filename);
    const repository = resolve(__dirname, '../../../..');
    hvigor.nodesEvaluated(() => {
        entry.registerTask({
            name: 'prepareRachelHarmony',
            postDependencies: ['default@PreBuild'],
            run() {
                const mode = hvigor.getParameter().getExtParam('buildMode') ?? 'debug';
                if (mode !== 'debug' && mode !== 'release') throw new Error(`Unsupported build mode: ${mode}`);
                const args = [':ylcs-app:harmony-app:prepareDevEcoProject', `-Pharmony.devEcoBuildMode=${mode}`];
                const windows = process.platform === 'win32';
                execFileSync(windows ? 'cmd.exe' : 'bash', windows ? ['/d', '/c', 'gradlew.bat', ...args] : ['gradlew', ...args], {
                    cwd: repository,
                    stdio: 'inherit'
                });
            }
        });
    });
}

export default {
    system: hapTasks
};
