import { window } from '@kit.ArkUI';
import { BusinessError } from '@kit.BasicServicesKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { ComposeAbility, ComposeApplicationBridge } from '../rachel/ComposeAbility';
import { createApplication, destroyApplication, notifyMemoryPressure, bindWindowOrientation,
    bindWindowHost, notifyWindowClosed } from 'libharmony_app_napi.so';

export default class EntryAbility extends ComposeAbility {
    protected readonly composeApplication: ComposeApplicationBridge = {
        createApplication, destroyApplication, notifyMemoryPressure, bindWindowOrientation, bindWindowHost, notifyWindowClosed
    };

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
