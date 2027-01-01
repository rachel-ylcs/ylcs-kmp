import { setupCalendar } from './calendar.js';
import { setupOverlay } from './overlay.js';

const app = document.querySelector('.yl-app');
if (app) {
    setupOverlay(app);
    setupCalendar(app);
    try {
        const { startScene } = await import('./scene.js');
        startScene(app);
    } catch (error) {
        console.warn('[yinlin] WebGL scene unavailable, using CSS fallback.', error);
        app.classList.add('is-fallback');
    }
}
