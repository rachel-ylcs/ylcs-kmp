import { common } from '@kit.AbilityKit';

export function createApplication(context: common.UIAbilityContext): void;
/** The host object supplies getOrientation() and setOrientation(mode). */
export function bindWindowOrientation(orientation: Object | null): void;
export function bindWindowHost(host: Object | null): void;
export function notifyWindowClosed(id: string): void;
export function dispatchChildBack(id: string): boolean;
export function bindWebViewHost(host: Object): void;
export function unbindWebViewHost(host: Object): void;
export function destroyApplication(): void;
export function notifyMemoryPressure(): void;
export function setForeground(foreground: boolean): void;
export function setViewport(id: number, left: number, top: number): void;
export function dispatchBack(): boolean;
