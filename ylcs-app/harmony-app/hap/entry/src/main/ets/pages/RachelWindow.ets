import { bindWebViewHost, dispatchChildBack, unbindWebViewHost } from 'libharmony_app_napi.so';
import { HarmonyWebViewOverlay } from '../rachel/HarmonyWebViewOverlay';

@Entry({ useSharedStorage: true })
@Component
struct RachelWindow {
    @LocalStorageLink('rachelComposeChildId') private componentId: string = '';
    private webViews?: HarmonyWebViewOverlay;

    aboutToAppear(): void {
        const id = this.componentId;
        if (id.length === 0) return;
        const ui = this.getUIContext();
        const overlay = new HarmonyWebViewOverlay(ui, () => ui.getComponentUtils().getRectangleById(id).windowOffset);
        bindWebViewHost(id, overlay, false);
        this.webViews = overlay;
    }

    aboutToDisappear(): void {
        const overlay = this.webViews;
        this.webViews = undefined;
        if (overlay) {
            try {
                unbindWebViewHost(this.componentId, overlay);
            } finally {
                overlay.close();
            }
        }
    }

    onBackPress(): boolean {
        return dispatchChildBack(this.componentId);
    }

    build() {
        if (this.componentId.length > 0) {
            XComponent({ id: this.componentId, type: XComponentType.SURFACE, libraryname: 'harmony_app_napi' })
                .id(this.componentId)
                .width('100%')
                .height('100%')
                .backgroundColor(Color.Transparent)
                .focusable(true)
                .focusOnTouch(true)
        }
    }
}

