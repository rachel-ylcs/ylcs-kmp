import { ComponentContent, UIContext } from '@kit.ArkUI';

export class HarmonyPlatformViewFrame {
    readonly x: number;
    readonly y: number;
    readonly width: number;
    readonly height: number;
    readonly clipX: number;
    readonly clipY: number;
    readonly clipWidth: number;
    readonly clipHeight: number;

    constructor(
        x: number = 0, y: number = 0, width: number = 1, height: number = 1,
        clipX: number = 0, clipY: number = 0, clipWidth: number = 0, clipHeight: number = 0
    ) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.clipX = clipX;
        this.clipY = clipY;
        this.clipWidth = clipWidth;
        this.clipHeight = clipHeight;
    }
}

/** Mounts ArkUI ComponentContent in the window that owns a Compose XComponent. */
export class HarmonyPlatformViewOverlay {
    private readonly ui: UIContext;
    private readonly surfaceOffset: () => Position;

    constructor(ui: UIContext, surfaceOffset: () => Position) {
        this.ui = ui;
        this.surfaceOffset = surfaceOffset;
    }

    mount<T extends Object>(builder: WrappedBuilder<[T]>, args: T): ComponentContent<T> {
        const content = new ComponentContent(this.ui, builder, args);
        let mounted = false;
        try {
            this.ui.getOverlayManager().addComponentContent(content);
            mounted = true;
            return content;
        } finally {
            if (!mounted) content.dispose();
        }
    }

    unmount<T extends Object>(content: ComponentContent<T>): void {
        try {
            this.ui.getOverlayManager().removeComponentContent(content);
        } finally {
            content.dispose();
        }
    }

    frame(x: number, y: number, width: number, height: number,
        clipX: number, clipY: number, clipWidth: number, clipHeight: number): HarmonyPlatformViewFrame {
        const offset = this.surfaceOffset();
        const left = typeof offset.x === 'number' ? offset.x : 0;
        const top = typeof offset.y === 'number' ? offset.y : 0;
        return new HarmonyPlatformViewFrame(x - clipX, y - clipY, width, height,
            clipX + left, clipY + top, clipWidth, clipHeight);
    }
}
