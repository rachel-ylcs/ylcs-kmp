import { dispatchChildBack } from 'libharmony_app_napi.so';

@Entry({ useSharedStorage: true })
@Component
struct RachelWindow {
    @LocalStorageLink('rachelComposeChildId') private componentId: string = '';

    onBackPress(): boolean {
        return dispatchChildBack(this.componentId);
    }

    build() {
        if (this.componentId.length > 0) {
            XComponent({ id: this.componentId, type: XComponentType.SURFACE, libraryname: 'harmony_app_napi' })
                .width('100%')
                .height('100%')
                .backgroundColor(Color.Transparent)
                .focusable(true)
        }
    }
}

