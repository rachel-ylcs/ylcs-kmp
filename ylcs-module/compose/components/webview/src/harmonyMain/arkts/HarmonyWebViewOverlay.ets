import { ComponentContent, UIContext } from '@kit.ArkUI';
import { webview } from '@kit.ArkWeb';
import { HarmonyPlatformViewFrame, HarmonyPlatformViewOverlay } from './HarmonyPlatformViewOverlay';

export type WebViewEvent = (kind: string, value: string, code: number, back: boolean, forward: boolean) => void;
export type WebViewIntercept = (response: boolean, url: string, body: string) => boolean;

class WebViewFrame {
    readonly placement: HarmonyPlatformViewFrame;
    readonly script: boolean;
    readonly popup: boolean;
    readonly storage: boolean;
    readonly file: boolean;
    readonly content: boolean;

    constructor(
        placement: HarmonyPlatformViewFrame = new HarmonyPlatformViewFrame(),
        script: boolean = true, popup: boolean = false, storage: boolean = false,
        file: boolean = false, content: boolean = false
    ) {
        this.placement = placement;
        this.script = script;
        this.popup = popup;
        this.storage = storage;
        this.file = file;
        this.content = content;
    }
}

class WebRequestObserver {
    private readonly intercept: WebViewIntercept;

    constructor(intercept: WebViewIntercept) {
        this.intercept = intercept;
    }

    accept(url: string): boolean {
        return this.intercept(false, url, '');
    }

    deliver(url: string, body: string): boolean {
        return body.length <= 1048576 && this.intercept(true, url, body);
    }
}

const observeRequests: ScriptItem = {
    scriptRules: ['*'],
    script: `(() => {
        const open = XMLHttpRequest.prototype.open;
        const send = XMLHttpRequest.prototype.send;
        const urls = new WeakMap();
        XMLHttpRequest.prototype.open = function(method, url, ...args) {
            const result = open.call(this, method, url, ...args);
            urls.set(this, new URL(String(url), document.baseURI).href);
            return result;
        };
        XMLHttpRequest.prototype.send = function(body) {
            const url = urls.get(this);
            this.addEventListener('load', () => {
                try {
                    const proxy = globalThis.RachelWebRequestObserver;
                    if (this.status >= 200 && this.status < 300 && proxy && proxy.accept(url) &&
                        (this.responseType === '' || this.responseType === 'text')) {
                        proxy.deliver(url, this.responseText);
                    }
                } catch (_) {}
            }, { once: true });
            return send.call(this, body);
        };
    })();`
};

class WebViewImplementation {
    readonly controller: webview.WebviewController = new webview.WebviewController();
    readonly observer: WebRequestObserver;
    readonly headless: boolean;
    private readonly event: WebViewEvent;
    private attached: boolean = false;
    private url: string;
    root?: ComponentContent<WebViewContent>;

    constructor(url: string, headless: boolean, event: WebViewEvent, intercept: WebViewIntercept) {
        this.url = url;
        this.headless = headless;
        this.event = event;
        this.observer = new WebRequestObserver((response: boolean, url: string, body: string): boolean => {
            const intercepted = intercept(response, url, body);
            if (response && intercepted && this.attached) this.controller.stop();
            return intercepted;
        });
    }

    attach(): void {
        this.attached = true;
        if (this.headless) {
            this.controller.registerJavaScriptProxy(this.observer, 'RachelWebRequestObserver', ['accept', 'deliver']);
        }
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
                if (this.headless) this.controller.deleteJavaScriptRegister('RachelWebRequestObserver');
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
        return !this.view.headless && this.frame.placement.clipWidth > 0 && this.frame.placement.clipHeight > 0;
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
            .javaScriptOnDocumentStart(args.view.headless ? [observeRequests] : [])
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

    create(id: number, url: string, headless: boolean, event: WebViewEvent, intercept: WebViewIntercept): void {
        const view = new WebViewImplementation(url, headless, event, intercept);
        this.views.set(id, view);
        if (headless) this.update(view, new WebViewFrame());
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
