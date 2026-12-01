import process from '@ohos.process';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { kotlinPid } from 'librachel_probe_napi.so';

@Entry
@Component
struct Index {
    @State private result: string = 'Checking Kotlin/Native…';

    aboutToAppear(): void {
        const expected = process.pid;
        try {
            const actual = kotlinPid();
            if (actual <= 0 || actual !== expected) {
                throw new Error('PID mismatch. Kotlin ' + actual + ' / process ' + expected);
            }
            this.result = 'Kotlin/Native and kotlinx libraries OK\nPID ' + actual;
            hilog.info(0x0000, 'RachelOhosProbe', 'PASS cinterop getpid=%{public}d process.pid=%{public}d coroutines=OK kotlinx=OK', actual, expected);
        } catch (error) {
            const message = (error as Error).message;
            this.result = message;
            hilog.error(0x0000, 'RachelOhosProbe', 'FAIL pid=%{public}d %{public}s', expected, message);
        }
    }

    build() {
        Column() {
            Text(this.result).fontSize(24).textAlign(TextAlign.Center)
        }
        .justifyContent(FlexAlign.Center)
        .width('100%')
        .height('100%')
    }
}
