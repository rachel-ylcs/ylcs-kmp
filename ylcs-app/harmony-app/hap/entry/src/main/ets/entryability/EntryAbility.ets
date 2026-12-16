import { AbilityConstant, common, Want } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { BusinessError } from '@kit.BasicServicesKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { ComposeAbility, ComposeApplicationBridge, ComposeWindowOrientation } from '../rachel/ComposeAbility';
import { HarmonyWindowHost } from '../rachel/HarmonyWindowHost';
import { installQrcodeScanKit } from '../rachel/HarmonyQrcodeBootstrap';
import { attachAbility, detachAbility, notifyMemoryPressure, bindWindowOrientation,
    bindWindowHost, notifyWindowClosed, bindQrcodeScanKit, openRachelLink } from 'libharmony_app_napi.so';

class EntryApplicationBridge implements ComposeApplicationBridge {
    attachAbility(context: common.UIAbilityContext, applicationContext: common.ApplicationContext): void {
        attachAbility(context, applicationContext);
    }

    detachAbility(): void {
        detachAbility();
    }

    notifyMemoryPressure(): void {
        notifyMemoryPressure();
    }

    bindWindowOrientation(orientation: ComposeWindowOrientation | null): void {
        bindWindowOrientation(orientation);
    }

    bindWindowHost(host: HarmonyWindowHost | null): void {
        bindWindowHost(host);
    }

    notifyWindowClosed(id: string): void {
        notifyWindowClosed(id);
    }
}

export default class EntryAbility extends ComposeAbility {
    protected readonly composeApplication: ComposeApplicationBridge = new EntryApplicationBridge();

    onCreate(want: Want, launchParam: AbilityConstant.LaunchParam): void {
        super.onCreate(want, launchParam);
        installQrcodeScanKit(bindQrcodeScanKit);
        if (want.uri) openRachelLink(want.uri);
    }

    onNewWant(want: Want, _launchParam: AbilityConstant.LaunchParam): void {
        if (want.uri) openRachelLink(want.uri);
    }

    protected onContentLoaded(mainWindow: window.Window): void {
        try {
            mainWindow.setWindowDecorVisible(false);
        } catch (error) {
            hilog.warn(0, 'RachelHarmony', 'Could not hide window decorations: %{public}s', (error as Error).message);
        }
        mainWindow.setWindowLayoutFullScreen(true).catch((error: BusinessError) => {
            hilog.warn(0, 'RachelHarmony', 'Could not extend the window layout: %{public}s', error.message);
        });
        mainWindow.setWindowSystemBarProperties({
            statusBarColor: '#101C2A',
            statusBarContentColor: '#FFFFFF',
            navigationBarColor: '#101C2A',
            navigationBarContentColor: '#FFFFFF'
        }).catch((error: BusinessError) => {
            hilog.warn(0, 'RachelHarmony', 'Could not update system bar colors: %{public}s', error.message);
        });
    }
}
