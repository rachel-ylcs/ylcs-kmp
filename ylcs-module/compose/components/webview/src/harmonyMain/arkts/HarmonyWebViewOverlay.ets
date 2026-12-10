import { ComponentContent, UIContext } from '@kit.ArkUI';
import { webview } from '@kit.ArkWeb';
import { HarmonyPlatformViewFrame, HarmonyPlatformViewOverlay } from './HarmonyPlatformViewOverlay';

export type WebViewEvent = (kind: string, value: string, code: number, back: boolean, forward: boolean) => void;

class WebViewFrame {
    readonly placement: HarmonyPlatformViewFrame;
    readonly script: boolean;
    readonly popup: boolean;
    readonly storage: boolean;
    readonly file: boolean;
    readonly content: boolean;

    constructor(
        placement: HarmonyPlatformViewFrame,
        script: boolean, popup: boolean, storage: boolean,
        file: boolean, content: boolean
    ) {
        this.placement = placement;
        this.script = script;
        this.popup = popup;
        this.storage = storage;
        this.file = file;
        this.content = content;
    }
}

class WebViewImplementation {
    readonly controller: webview.WebviewController = new webview.WebviewController();
    private readonly event: WebViewEvent;
    private attached: boolean = false;
    private url: string;
    root?: ComponentContent<WebViewContent>;

    constructor(url: string, event: WebViewEvent) {
        this.url = url;
        this.event = event;
    }

    attach(): void {
        this.attached = true;
        if (this.url.length > 0) this.controller.loadUrl(this.url);
    }

    emit(kind: string, value: string = '', code: number = 0): void {
        if (this.attached) {
            this.event(kind, value, code, this.controller.accessBackward(), this.controller.accessForward());
        }
    }

    command(action: string, value: string): void {
        if (action === 'load') {
            this.url = value;
            if (this.attached) this.controller.loadUrl(value);
        } else if (this.attached) {
            if (action === 'back' && this.controller.accessBackward()) this.controller.backward();
            if (action === 'forward' && this.controller.accessForward()) this.controller.forward();
            if (action === 'script') {
                this.controller.runJavaScript(value).catch(() => this.emit('error', 'JavaScript execution failed', -1));
            }
        }
    }

    dispose(overlay: HarmonyPlatformViewOverlay): void {
        const root = this.root;
        this.root = undefined;
        try {
            if (this.attached) {
                this.attached = false;
                this.controller.stop();
            }
        } finally {
            if (root) overlay.unmount(root);
        }
    }
}

class WebViewContent {
    readonly view: WebViewImplementation;
    readonly frame: WebViewFrame;

    constructor(view: WebViewImplementation, frame: WebViewFrame) {
        this.view = view;
        this.frame = frame;
    }

    get interactive(): boolean {
        return this.frame.placement.clipWidth > 0 && this.frame.placement.clipHeight > 0;
    }
}

@Builder
function buildHarmonyWebView(args: WebViewContent): void {
    Stack({ alignContent: Alignment.TopStart }) {
        Web({ src: 'about:blank', controller: args.view.controller })
            .width(Math.max(1, args.frame.placement.width))
            .height(Math.max(1, args.frame.placement.height))
            .position({ x: args.frame.placement.x, y: args.frame.placement.y })
            .focusable(args.interactive)
            .hitTestBehavior(args.interactive ? HitTestMode.Default : HitTestMode.None)
            .onFocus(() => args.view.emit('focus'))
            .javaScriptAccess(args.frame.script)
            .allowWindowOpenMethod(args.frame.popup)
            .domStorageAccess(args.frame.storage)
            .fileAccess(args.frame.file)
            .onControllerAttached(() => args.view.attach())
            .onPageBegin((event) => args.view.emit('begin', event.url))
            .onPageEnd((event) => args.view.emit('end', event.url))
            .onProgressChange((event) => args.view.emit('progress', '', event.newProgress))
            .onTitleReceive((event) => args.view.emit('title', event.title))
            .onErrorReceive((event) => {
                if (event.request.isMainFrame()) args.view.emit('error', event.error.getErrorInfo(), event.error.getErrorCode());
            })
            .onLoadIntercept((event) => {
                const url = event.data.getRequestUrl();
                return (!args.frame.content && url.startsWith('content:')) || (!args.frame.file && url.startsWith('file:'));
            })
    }
    .width(Math.max(1, args.frame.placement.clipWidth))
    .height(Math.max(1, args.frame.placement.clipHeight))
    .position({ x: args.frame.placement.clipX, y: args.frame.placement.clipY })
    .clip(true)
    .opacity(args.interactive ? 1 : 0)
    .hitTestBehavior(args.interactive ? HitTestMode.Default : HitTestMode.None)
}

/** Owns the ArkUI Web nodes that overlay one Compose XComponent in this window. */
export class HarmonyWebViewOverlay {
    private readonly views: Map<number, WebViewImplementation> = new Map();
    private readonly overlay: HarmonyPlatformViewOverlay;

    constructor(ui: UIContext, surfaceOffset: () => Position) {
        this.overlay = new HarmonyPlatformViewOverlay(ui, surfaceOffset);
    }

    create(id: number, url: string, event: WebViewEvent): void {
        const view = new WebViewImplementation(url, event);
        this.views.set(id, view);
    }

    layout(id: number, x: number, y: number, width: number, height: number,
        clipX: number, clipY: number, clipWidth: number, clipHeight: number, script: boolean,
        popup: boolean, storage: boolean, file: boolean, content: boolean): void {
        const view = this.views.get(id);
        if (view) {
            const placement = this.overlay.frame(x, y, width, height, clipX, clipY, clipWidth, clipHeight);
            this.update(view, new WebViewFrame(placement, script, popup, storage, file, content));
        }
    }

    command(id: number, action: string, value: string): void {
        this.views.get(id)?.command(action, value);
    }

    dispose(id: number): void {
        const view = this.views.get(id);
        this.views.delete(id);
        view?.dispose(this.overlay);
    }

    close(): void {
        this.views.forEach((_view: WebViewImplementation, id: number): void => { this.dispose(id); });
    }

    private update(view: WebViewImplementation, frame: WebViewFrame): void {
        const args = new WebViewContent(view, frame);
        const root = view.root;
        if (root) root.update(args);
        else view.root = this.overlay.mount(wrapBuilder(buildHarmonyWebView), args);
    }
}
