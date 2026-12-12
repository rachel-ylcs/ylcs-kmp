import { AbilityConstant, Want } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { BusinessError } from '@kit.BasicServicesKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { ComposeAbility, ComposeApplicationBridge } from '../rachel/ComposeAbility';
import { installQrcodeScanKit } from '../rachel/HarmonyQrcodeBootstrap';
import { attachAbility, detachAbility, notifyMemoryPressure, bindWindowOrientation,
    bindWindowHost, notifyWindowClosed, bindQrcodeScanKit, openRachelLink } from 'libharmony_app_napi.so';

export default class EntryAbility extends ComposeAbility {
    protected readonly composeApplication: ComposeApplicationBridge = {
        attachAbility, detachAbility, notifyMemoryPressure, bindWindowOrientation, bindWindowHost, notifyWindowClosed
    };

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
