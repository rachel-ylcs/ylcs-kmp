import { hilog } from '@kit.PerformanceAnalysisKit';
import { dispatchBack, setForeground, setViewport } from 'librachel_example_napi.so';

@Entry({ useSharedStorage: true })
@Component
struct Index {
    @LocalStorageLink('rachelComposeForeground') @Watch('updateForeground') private foreground: boolean = false;
    @LocalStorageLink('rachelComposeWindowId') @Watch('updateViewport') private windowId: number = 0;
    @LocalStorageLink('rachelComposeAvoidAreaRevision') @Watch('updateViewport') private avoidAreaRevision: number = 0;

    aboutToAppear(): void {
        this.updateForeground();
    }

    private updateForeground(): void {
        setForeground(this.foreground);
    }

    private updateViewport(): void {
        if (this.windowId === 0) {
            setViewport(0, 0, 0);
            return;
        }
        try {
            const rect = this.getUIContext().getComponentUtils().getRectangleById('compose-counter');
            if (rect.size.width > 0 && rect.size.height > 0) {
                setViewport(this.windowId, Math.round(rect.windowOffset.x), Math.round(rect.windowOffset.y));
            }
        } catch (error) {
            hilog.warn(0, 'RachelHarmonyExample', 'Could not update viewport: %{public}s', (error as Error).message);
        }
    }

    onBackPress(): boolean {
        return dispatchBack();
    }

    build() {
        Column() {
            XComponent({ id: 'compose-counter', type: XComponentType.SURFACE, libraryname: 'rachel_example_napi' })
                .id('compose-counter')
                .width('100%')
                .layoutWeight(1)
                .focusable(true)
                .focusOnTouch(true)
                .onAreaChange(() => this.updateViewport())
        }
        .width('100%')
        .height('100%')
    }
}
