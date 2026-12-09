import { application, common, Configuration, UIAbility, Want, AbilityConstant } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { HarmonyWindowHost } from './HarmonyWindowHost';

export interface ComposeApplicationBridge {
    attachAbility(context: common.UIAbilityContext, applicationContext: common.ApplicationContext): void;
    detachAbility(): void;
    notifyMemoryPressure(): void;
    bindWindowOrientation(orientation: ComposeWindowOrientation | null): void;
    bindWindowHost?(host: HarmonyWindowHost | null): void;
    notifyWindowClosed?(id: string): void;
}

export interface ComposeWindowOrientation {
    getOrientation(): number;
    setOrientation(mode: number): void;
}

class AbilityWindowOrientation implements ComposeWindowOrientation {
    private readonly mainWindow: window.Window;
    private readonly initial: window.Orientation;
    private preferred?: window.Orientation;
    private pending: Promise<void> = Promise.resolve();
    private revision: number = 0;
    private closed: boolean = false;

    constructor(mainWindow: window.Window) {
        this.mainWindow = mainWindow;
        this.initial = mainWindow.getPreferredOrientation();
    }

    getOrientation(): number {
        switch (this.preferred ?? this.mainWindow.getPreferredOrientation()) {
            case window.Orientation.PORTRAIT:
            case window.Orientation.PORTRAIT_INVERTED:
                return 1;
            case window.Orientation.LANDSCAPE:
            case window.Orientation.LANDSCAPE_INVERTED:
                return 2;
        }
        const rect = this.mainWindow.getWindowProperties().windowRect;
        return rect.width > rect.height ? 2 : 1;
    }

    setOrientation(mode: number): void {
        const preferred = mode === 2 ? window.Orientation.LANDSCAPE :
            mode === 1 ? window.Orientation.PORTRAIT : this.initial;
        const revision = ++this.revision;
        this.preferred = preferred;
        this.pending = this.pending.then(async (): Promise<void> => {
            if (!this.closed && revision === this.revision) {
                await this.mainWindow.setPreferredOrientation(preferred);
            }
        }).catch((error: Error): void => {
            hilog.warn(0x0000, 'ComposeAbility', 'Failed to set window orientation: %{public}s', error.message);
        }).then((): void => {
            if (revision === this.revision) this.preferred = undefined;
        });
    }

    close(): void {
        this.closed = true;
    }
}

export abstract class ComposeAbility extends UIAbility {
    protected abstract readonly composeApplication: ComposeApplicationBridge;
    private readonly composeStorage: LocalStorage = new LocalStorage();
    private mainWindow?: window.Window;
    private windowOrientation?: AbilityWindowOrientation;
    private childWindows?: HarmonyWindowHost;
    private avoidAreaRevision: number = 0;
    private configurationRevision: number = 0;
    private readonly onAvoidAreaChange = (_: window.AvoidAreaOptions): void => {
        this.composeStorage.setOrCreate('rachelComposeAvoidAreaRevision', ++this.avoidAreaRevision);
    };

    protected getContentPage(): string {
        return 'pages/Index';
    }

    protected getSubWindowPage(): string {
        return 'pages/RachelWindow';
    }

    protected onContentLoaded(_window: window.Window): void {}

    onCreate(_want: Want, _launchParam: AbilityConstant.LaunchParam): void {
        this.composeApplication.attachAbility(this.context, application.getApplicationContextInstance());
    }

    onDestroy(): void {
        this.releaseChildWindows();
        this.windowOrientation?.close();
        this.composeApplication.detachAbility();
    }

    onMemoryLevel(_level: AbilityConstant.MemoryLevel): void {
        this.composeApplication.notifyMemoryPressure();
    }

    onWindowStageCreate(windowStage: window.WindowStage): void {
        const page = this.getContentPage();
        if (this.composeApplication.bindWindowHost) {
            const host = new HarmonyWindowHost(windowStage, this.getSubWindowPage(), (id: string): void => {
                this.composeApplication.notifyWindowClosed?.(id);
            });
            this.composeApplication.bindWindowHost(host);
            this.childWindows = host;
        }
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
        if (this.mainWindow) {
            try {
                const orientation = new AbilityWindowOrientation(this.mainWindow);
                this.composeApplication.bindWindowOrientation(orientation);
                this.windowOrientation = orientation;
            } catch (error) {
                hilog.warn(0x0000, 'ComposeAbility', 'Failed to bind window orientation: %{public}s', (error as Error).message);
            }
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
        this.releaseChildWindows();
        const orientation = this.windowOrientation;
        this.windowOrientation = undefined;
        if (orientation) {
            orientation.close();
            try {
                this.composeApplication.bindWindowOrientation(null);
            } catch (error) {
                hilog.warn(0x0000, 'ComposeAbility', 'Failed to unbind window orientation: %{public}s', (error as Error).message);
            }
        }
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

    private releaseChildWindows(): void {
        const host = this.childWindows;
        this.childWindows = undefined;
        if (!host) return;
        try {
            this.composeApplication.bindWindowHost?.(null);
        } catch (error) {
            hilog.warn(0x0000, 'ComposeAbility', 'Failed to unbind child windows: %{public}s', (error as Error).message);
        } finally {
            host.dispose();
        }
    }
}
