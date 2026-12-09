import { hilog } from '@kit.PerformanceAnalysisKit';
import { bindWebViewHost, dispatchBack, setForeground, setViewport, unbindWebViewHost } from 'libharmony_app_napi.so';
import { HarmonyWebViewOverlay } from '../rachel/HarmonyWebViewOverlay';

@Entry({ useSharedStorage: true })
@Component
struct Index {
    @LocalStorageLink('rachelComposeForeground') @Watch('updateForeground') private foreground: boolean = false;
    @LocalStorageLink('rachelComposeWindowId') @Watch('updateViewport') private windowId: number = 0;
    @LocalStorageLink('rachelComposeAvoidAreaRevision') @Watch('updateViewport') private avoidAreaRevision: number = 0;
    private webViews?: HarmonyWebViewOverlay;

    aboutToAppear(): void {
        this.updateForeground();
        const overlay = new HarmonyWebViewOverlay(this.getUIContext(), () => {
            return this.getUIContext().getComponentUtils().getRectangleById('rachel-portal').windowOffset;
        });
        bindWebViewHost('rachel-portal', overlay, true);
        this.webViews = overlay;
    }

    aboutToDisappear(): void {
        const overlay = this.webViews;
        this.webViews = undefined;
        if (overlay) {
            try {
                unbindWebViewHost('rachel-portal', overlay);
            } finally {
                overlay.close();
            }
        }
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
            const rect = this.getUIContext().getComponentUtils().getRectangleById('rachel-portal');
            if (rect.size.width > 0 && rect.size.height > 0) {
                setViewport(this.windowId, Math.round(rect.windowOffset.x), Math.round(rect.windowOffset.y));
            }
        } catch (error) {
            hilog.warn(0, 'RachelHarmony', 'Could not update viewport: %{public}s', (error as Error).message);
        }
    }

    onBackPress(): boolean {
        return dispatchBack();
    }

    build() {
        Column() {
            XComponent({ id: 'rachel-portal', type: XComponentType.SURFACE, libraryname: 'harmony_app_napi' })
                .id('rachel-portal')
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
