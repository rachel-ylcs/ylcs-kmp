import { common } from '@kit.AbilityKit';

export function createApplication(context: common.UIAbilityContext): void;
export function destroyApplication(): void;
export function notifyMemoryPressure(): void;
export function setForeground(foreground: boolean): void;
export function setViewport(id: number, left: number, top: number): void;
export function dispatchBack(): boolean;
