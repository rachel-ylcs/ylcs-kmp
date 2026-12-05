import process from '@ohos.process';
import { ConfigurationConstant } from '@kit.AbilityKit';
import { KeyboardAvoidMode } from '@kit.ArkUI';
import { resourceManager } from '@kit.LocalizationKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { dispatchComposeBack, kotlinPid, refreshComposeTheme, renderSkiko, requestClipboardPaste, setComposeForeground, setComposeViewport } from 'librachel_probe_napi.so';

class ProbeSurfaceController extends XComponentController {
    onSurfaceChanged(surfaceId: string, rect: SurfaceRect): void {
        if (rect.surfaceWidth <= 0 || rect.surfaceHeight <= 0) return;
        const pid = process.pid;
        try {
            const backend = renderSkiko(surfaceId, rect.surfaceWidth, rect.surfaceHeight);
            hilog.info(0x0000, 'RachelOhosProbe', 'PASS skiko pid=%{public}d surface=XComponent backend=%{public}s width=%{public}d height=%{public}d',
                pid, backend === 2 ? 'OpenGL' : 'Raster', rect.surfaceWidth, rect.surfaceHeight);
        } catch (error) {
            hilog.error(0x0000, 'RachelOhosProbe', 'FAIL pid=%{public}d Skiko %{public}s', pid, (error as Error).message);
        }
    }
}

@Entry({ useSharedStorage: true })
@Component
struct Index {
    @LocalStorageLink('rachelComposeForeground') @Watch('updateComposeForeground') private foreground: boolean = false;
    @LocalStorageLink('rachelComposeWindowId') @Watch('updateComposeViewport') private windowId: number = 0;
    @LocalStorageLink('rachelComposeAvoidAreaRevision') @Watch('updateComposeViewport') private avoidAreaRevision: number = 0;
    @LocalStorageLink('rachelComposeConfigurationRevision') @Watch('updateComposeTheme') private configurationRevision: number = 0;
    @State private result: string = 'Checking Kotlin/Native…';
    @State private foundationsReady: boolean = false;
    private surface = new ProbeSurfaceController();
    private overrideColorMode: boolean = false;

    aboutToAppear(): void {
        this.getUIContext().setKeyboardAvoidMode(KeyboardAvoidMode.NONE);
        this.updateComposeForeground();
        this.verify();
    }

    private updateComposeForeground(): void {
        setComposeForeground(this.foreground);
    }

    private updateComposeTheme(): void {
        try {
            const context = this.getUIContext().getHostContext();
            if (context) refreshComposeTheme(context.resourceManager);
        } catch (error) {
            hilog.error(0x0000, 'RachelOhosProbe', 'FAIL pid=%{public}d theme update %{public}s', process.pid, (error as Error).message);
        }
    }

    private toggleVerificationTheme(): void {
        try {
            const context = this.getUIContext().getHostContext();
            if (!context) throw new Error('Missing the Ability context');
            let mode = ConfigurationConstant.ColorMode.COLOR_MODE_NOT_SET;
            if (!this.overrideColorMode) {
                const dark = context.resourceManager.getConfigurationSync().colorMode === resourceManager.ColorMode.DARK;
                mode = dark ? ConfigurationConstant.ColorMode.COLOR_MODE_LIGHT : ConfigurationConstant.ColorMode.COLOR_MODE_DARK;
            }
            context.getApplicationContext().setColorMode(mode);
            this.overrideColorMode = !this.overrideColorMode;
        } catch (error) {
            hilog.error(0x0000, 'RachelOhosProbe', 'FAIL pid=%{public}d theme switch %{public}s', process.pid, (error as Error).message);
        }
    }

    private updateComposeViewport(): void {
        if (this.windowId === 0) {
            setComposeViewport(0, 0, 0);
            return;
        }
        if (!this.foundationsReady) return;
        try {
            const info = this.getUIContext().getComponentUtils().getRectangleById('compose-probe');
            if (info.size.width <= 0 || info.size.height <= 0) return;
            setComposeViewport(this.windowId, Math.round(info.windowOffset.x), Math.round(info.windowOffset.y));
        } catch (error) {
            hilog.warn(0x0000, 'RachelOhosProbe', 'Could not update Compose viewport: %{public}s', (error as Error).message);
        }
    }

    onBackPress(): boolean {
        const consumed = dispatchComposeBack();
        hilog.info(0x0000, 'RachelOhosProbe', 'PASS system-back pid=%{public}d consumed=%{public}s', process.pid, consumed ? 'true' : 'false');
        return consumed;
    }

    private async verify(): Promise<void> {
        const expected = process.pid;
        try {
            const context = this.getUIContext().getHostContext();
            if (!context) throw new Error('Missing the Ability context');
            const actual = await kotlinPid(context.resourceManager);
            if (actual <= 0 || actual !== expected) {
                throw new Error('PID mismatch. Kotlin ' + actual + ' / process ' + expected);
            }
            this.updateComposeTheme();
            this.result = 'Kotlin/Native Compose probe\nPID ' + actual;
            hilog.info(0x0000, 'RachelOhosProbe', 'PASS cinterop getpid=%{public}d process.pid=%{public}d skiko=OK resources=OK', actual, expected);
            this.foundationsReady = true;
        } catch (error) {
            const message = (error as Error).message;
            this.result = message;
            hilog.error(0x0000, 'RachelOhosProbe', 'FAIL pid=%{public}d %{public}s', expected, message);
        }
    }

    build() {
        Column() {
            Row({ space: 12 }) {
                Text(this.result).fontSize(24).textAlign(TextAlign.Center).maxLines(2)
                if (this.foundationsReady) {
                    Button('切换主题').id('theme-probe').onClick(() => this.toggleVerificationTheme())
                    Row() {
                        PasteButton().onClick((_event: ClickEvent, result: PasteButtonOnClickResult) => {
                            requestClipboardPaste(result === PasteButtonOnClickResult.SUCCESS);
                        })
                    }.id('clipboard-paste-probe')
                }
            }.justifyContent(FlexAlign.Center).width('100%')
            XComponent({ id: 'skiko-probe', type: XComponentType.SURFACE, controller: this.surface })
                .width(120)
                .height(72)
            if (this.foundationsReady) {
                XComponent({ id: 'compose-probe', type: XComponentType.SURFACE, libraryname: 'rachel_probe_napi' })
                    .id('compose-probe')
                    .focusable(true)
                    .focusOnTouch(true)
                    .width('100%')
                    .layoutWeight(1)
                    .onAreaChange(() => this.updateComposeViewport())
            }
        }
        .justifyContent(FlexAlign.Center)
        .width('100%')
        .height('100%')
    }
}
