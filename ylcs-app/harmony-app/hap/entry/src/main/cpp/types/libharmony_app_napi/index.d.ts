import { common } from '@kit.AbilityKit';

export function attachAbility(context: common.UIAbilityContext, applicationContext: common.ApplicationContext): void;
/** The host object supplies getOrientation() and setOrientation(mode). */
export function bindWindowOrientation(orientation: Object | null): void;
export function bindWindowHost(host: Object | null): void;
export function notifyWindowClosed(id: string): void;
export function dispatchChildBack(id: string): boolean;
export function bindWebViewHost(surfaceId: string, host: Object): void;
export function unbindWebViewHost(surfaceId: string, host: Object): void;
export function bindQrcodeScanKit(kit: Object): void;
export function openRachelLink(uri: string): void;
export function detachAbility(): void;
export function notifyMemoryPressure(): void;
export function setForeground(foreground: boolean): void;
export function setViewport(id: number, left: number, top: number): void;
export function dispatchBack(): boolean;
