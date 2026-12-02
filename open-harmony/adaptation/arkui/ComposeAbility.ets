import { UIAbility } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';

export abstract class ComposeAbility extends UIAbility {
    private readonly composeStorage: LocalStorage = new LocalStorage();

    protected getContentPage(): string {
        return 'pages/Index';
    }

    onWindowStageCreate(windowStage: window.WindowStage): void {
        const page = this.getContentPage();
        this.composeStorage.setOrCreate('rachelComposeForeground', false);
        windowStage.loadContent(page, this.composeStorage, (error) => {
            if (error.code !== 0) {
                hilog.error(0x0000, 'ComposeAbility', 'Failed to load %{public}s: %{public}s', page, error.message);
            }
        });
    }

    onForeground(): void {
        this.composeStorage.setOrCreate('rachelComposeForeground', true);
    }

    onBackground(): void {
        this.composeStorage.setOrCreate('rachelComposeForeground', false);
    }

    onWindowStageDestroy(): void {
        this.composeStorage.setOrCreate('rachelComposeForeground', false);
    }
}
