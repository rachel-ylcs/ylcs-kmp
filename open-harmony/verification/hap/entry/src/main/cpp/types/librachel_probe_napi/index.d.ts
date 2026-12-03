import resourceManager from '@ohos.resourceManager';

export function kotlinPid(resources: resourceManager.ResourceManager): Promise<number>;
export function setComposeForeground(foreground: boolean): void;
export function refreshComposeTheme(resources: resourceManager.ResourceManager): void;
export function setComposeViewport(windowId: number, left: number, top: number): void;
export function dispatchComposeBack(): boolean;
export function requestClipboardPaste(granted: boolean): void;
export function renderSkiko(surfaceId: string, width: number, height: number): number;
