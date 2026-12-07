import { common, Configuration, UIAbility, Want, AbilityConstant } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';

export interface ComposeApplicationBridge {
    createApplication(context: common.UIAbilityContext): void;
    destroyApplication(): void;
    notifyMemoryPressure(): void;
}

export abstract class ComposeAbility extends UIAbility {
    protected abstract readonly composeApplication: ComposeApplicationBridge;
    private readonly composeStorage: LocalStorage = new LocalStorage();
    private mainWindow?: window.Window;
    private avoidAreaRevision: number = 0;
    private configurationRevision: number = 0;
    private readonly onAvoidAreaChange = (_: window.AvoidAreaOptions): void => {
        this.composeStorage.setOrCreate('rachelComposeAvoidAreaRevision', ++this.avoidAreaRevision);
    };

    protected getContentPage(): string {
        return 'pages/Index';
    }

    protected onContentLoaded(_window: window.Window): void {}

    onCreate(_want: Want, _launchParam: AbilityConstant.LaunchParam): void {
        this.composeApplication.createApplication(this.context);
    }

    onDestroy(): void {
        this.composeApplication.destroyApplication();
    }

    onMemoryLevel(_level: AbilityConstant.MemoryLevel): void {
        this.composeApplication.notifyMemoryPressure();
    }

    onWindowStageCreate(windowStage: window.WindowStage): void {
        const page = this.getContentPage();
        this.composeStorage.setOrCreate('rachelComposeForeground', false);
        this.composeStorage.setOrCreate('rachelComposeWindowId', 0);
        this.composeStorage.setOrCreate('rachelComposeAvoidAreaRevision', this.avoidAreaRevision);
        this.composeStorage.setOrCreate('rachelComposeConfigurationRevision', this.configurationRevision);
        try {
            const mainWindow = windowStage.getMainWindowSync();
            const windowId = mainWindow.getWindowProperties().id;
            this.composeStorage.setOrCreate('rachelComposeWindowId', windowId);
            mainWindow.on('avoidAreaChange', this.onAvoidAreaChange);
            this.mainWindow = mainWindow;
        } catch (error) {
            hilog.error(0x0000, 'ComposeAbility', 'Failed to initialize window insets: %{public}s', (error as Error).message);
        }
        windowStage.loadContent(page, this.composeStorage, (error) => {
            if (error.code !== 0) {
                hilog.error(0x0000, 'ComposeAbility', 'Failed to load %{public}s: %{public}s', page, error.message);
                return;
            }
            if (this.mainWindow) this.onContentLoaded(this.mainWindow);
        });
    }

    onConfigurationUpdate(_: Configuration): void {
        this.composeStorage.setOrCreate('rachelComposeConfigurationRevision', ++this.configurationRevision);
    }

    onForeground(): void {
        this.composeStorage.setOrCreate('rachelComposeForeground', true);
    }

    onBackground(): void {
        this.composeStorage.setOrCreate('rachelComposeForeground', false);
    }

    onWindowStageDestroy(): void {
        try {
            this.mainWindow?.off('avoidAreaChange', this.onAvoidAreaChange);
        } catch (error) {
            hilog.warn(0x0000, 'ComposeAbility', 'Failed to remove the window insets listener: %{public}s', (error as Error).message);
        } finally {
            this.mainWindow = undefined;
            this.composeStorage.setOrCreate('rachelComposeWindowId', 0);
            this.composeStorage.setOrCreate('rachelComposeForeground', false);
        }
    }
}
