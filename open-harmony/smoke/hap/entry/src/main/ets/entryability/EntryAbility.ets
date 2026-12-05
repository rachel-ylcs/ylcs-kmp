import { window } from '@kit.ArkUI';
import { ConfigurationConstant } from '@kit.AbilityKit';
import { BusinessError } from '@kit.BasicServicesKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import process from '@ohos.process';
import { ComposeAbility } from '../rachel/ComposeAbility';

export default class EntryAbility extends ComposeAbility {
    onCreate(): void {
        try {
            this.context.getApplicationContext().setColorMode(ConfigurationConstant.ColorMode.COLOR_MODE_NOT_SET);
        } catch (error) {
            hilog.error(0x0000, 'RachelOhosProbe', 'FAIL pid=%{public}d initial color mode %{public}s', process.pid, (error as Error).message);
        }
    }

    onWindowStageCreate(windowStage: window.WindowStage): void {
        super.onWindowStageCreate(windowStage);
        windowStage.getMainWindowSync().setWindowLayoutFullScreen(true).catch((error: BusinessError) => {
            hilog.error(0x0000, 'RachelOhosProbe', 'FAIL pid=%{public}d fullscreen layout %{public}s', process.pid, error.message);
        });
    }
}
