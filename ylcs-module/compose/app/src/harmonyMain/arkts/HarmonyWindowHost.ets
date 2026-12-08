import { display, window } from '@kit.ArkUI';
import { hilog } from '@kit.PerformanceAnalysisKit';

class ChildWindow {
    window?: window.Window;
}

/** Owns the child windows of one WindowStage. Each child gets its own XComponent and LocalStorage. */
export class HarmonyWindowHost {
    private readonly stage: window.WindowStage;
    private readonly page: string;
    private readonly notifyClosed: (id: string) => void;
    private readonly children = new Map<string, ChildWindow>();
    private disposed: boolean = false;

    constructor(stage: window.WindowStage, page: string, notifyClosed: (id: string) => void) {
        this.stage = stage;
        this.page = page;
        this.notifyClosed = notifyClosed;
    }

    async open(id: string, widthDp: number, heightDp: number, bottomMarginDp: number,
        transparent: boolean, touchable: boolean, focusable: boolean): Promise<number> {
        if (this.disposed || this.children.has(id)) throw new Error('Cannot open the Compose child window');
        const child = new ChildWindow();
        this.children.set(id, child);
        try {
            const parent = this.stage.getMainWindowSync().getWindowProperties().windowRect;
            if (parent.width <= 0 || parent.height <= 0) throw new Error('The Compose main window has no geometry');
            const scale = display.getDefaultDisplaySync().densityPixels;
            const width = widthDp === 0 ? parent.width : Math.min(parent.width, Math.max(1, Math.round(widthDp * scale)));
            const height = Math.min(parent.height, Math.max(1, Math.round(heightDp * scale)));
            const margin = Math.min(parent.height - height, Math.max(0, Math.round(bottomMarginDp * scale)));
            const bounds: window.Rect = {
                left: parent.left + Math.round((parent.width - width) / 2),
                top: parent.top + parent.height - height - margin,
                width: width,
                height: height
            };
            const win = await this.stage.createSubWindowWithOptions(id, { title: '', decorEnabled: false, windowRect: bounds });
            if (this.children.get(id) !== child) {
                await win.destroyWindow();
                throw new Error('The Compose child window was closed during creation');
            }

            child.window = win;
            win.on('windowEvent', (event: window.WindowEventType): void => {
                if (event === window.WindowEventType.WINDOW_DESTROYED && this.children.get(id) === child) {
                    this.children.delete(id);
                    this.notifyClosed(id);
                }
            });
            const storage = new LocalStorage();
            storage.setOrCreate('rachelComposeChildId', id);
            await win.loadContent(this.page, storage);
            if (transparent) win.setWindowBackgroundColor('#00000000');
            await win.setWindowFocusable(focusable);
            await win.setWindowTouchable(touchable);
            if (this.children.get(id) !== child) throw new Error('The Compose child window was closed before showing');
            await win.showWindow();
            return win.getWindowProperties().id;
        } catch (error) {
            this.close(id);
            const message = (error as Error).message;
            hilog.warn(0x0000, 'HarmonyWindowHost', 'Could not open the Compose child window: %{public}s', message);
            throw new Error(message);
        }
    }

    close(id: string): void {
        const child = this.children.get(id);
        this.children.delete(id);
        child?.window?.destroyWindow().catch((error: Error): void => {
            hilog.warn(0x0000, 'HarmonyWindowHost', 'Could not destroy the Compose child window: %{public}s', error.message);
        });
    }

    dispose(): void {
        this.disposed = true;
        this.children.forEach((_child: ChildWindow, id: string): void => this.close(id));
    }
}
