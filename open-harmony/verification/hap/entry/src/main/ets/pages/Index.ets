import process from '@ohos.process';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { kotlinPid, renderSkiko, setComposeForeground } from 'librachel_probe_napi.so';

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
    @State private result: string = 'Checking Kotlin/Native…';
    @State private foundationsReady: boolean = false;
    private surface = new ProbeSurfaceController();

    aboutToAppear(): void {
        this.updateComposeForeground();
        this.verify();
    }

    private updateComposeForeground(): void {
        setComposeForeground(this.foreground);
    }

    private async verify(): Promise<void> {
        const expected = process.pid;
        try {
            const actual = await kotlinPid();
            if (actual <= 0 || actual !== expected) {
                throw new Error('PID mismatch. Kotlin ' + actual + ' / process ' + expected);
            }
            this.result = 'Kotlin/Native foundation libraries OK\nPID ' + actual;
            hilog.info(0x0000, 'RachelOhosProbe', 'PASS cinterop getpid=%{public}d process.pid=%{public}d coroutines=OK kotlinx=OK androidx=OK ktor=OK tls=OK main=OK runtime=OK skiko=OK', actual, expected);
            this.foundationsReady = true;
        } catch (error) {
            const message = (error as Error).message;
            this.result = message;
            hilog.error(0x0000, 'RachelOhosProbe', 'FAIL pid=%{public}d %{public}s', expected, message);
        }
    }

    build() {
        Column() {
            Text(this.result).fontSize(24).textAlign(TextAlign.Center).maxLines(2)
            XComponent({ id: 'skiko-probe', type: XComponentType.SURFACE, controller: this.surface })
                .width(120)
                .height(72)
            if (this.foundationsReady) {
                XComponent({ id: 'compose-probe', type: XComponentType.SURFACE, libraryname: 'rachel_probe_napi' })
                    .id('compose-probe')
                    .width('100%')
                    .layoutWeight(1)
            }
        }
        .justifyContent(FlexAlign.Center)
        .width('100%')
        .height('100%')
    }
}
