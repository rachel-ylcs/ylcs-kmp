export function setupOverlay(app) {
    const dialog = document.getElementById('yl-download');
    const title = document.getElementById('yl-download-title');
    const openers = Array.from(document.querySelectorAll('[data-open-download]'));
    const closers = Array.from(document.querySelectorAll('[data-close-download]'));
    let lastTrigger = null;

    const setExpanded = (value) => openers.forEach((button) => button.setAttribute('aria-expanded', value));

    openers.forEach((button) => {
        button.addEventListener('click', () => {
            if (!dialog || typeof dialog.showModal !== 'function' || dialog.open) return;
            lastTrigger = button;
            dialog.showModal();
            setExpanded('true');
            window.requestAnimationFrame(() => title?.focus({ preventScroll: true }));
        });
    });

    closers.forEach((button) => button.addEventListener('click', () => dialog?.close()));

    if (dialog) {
        dialog.addEventListener('click', (event) => {
            if (event.target === dialog) dialog.close();
        });
        dialog.addEventListener('keydown', (event) => {
            if (event.key !== 'Tab') return;
            const focusables = Array.from(dialog.querySelectorAll('a[href], button:not([disabled])')).filter((el) => el.getClientRects().length > 0);
            if (!focusables.length) return;
            const first = focusables[0];
            const last = focusables[focusables.length - 1];
            const active = document.activeElement;
            if (event.shiftKey && (active === first || active === title || active === dialog)) {
                event.preventDefault();
                last.focus();
            } else if (!event.shiftKey && active === last) {
                event.preventDefault();
                first.focus();
            }
        });
        dialog.addEventListener('close', () => {
            setExpanded('false');
            const focusTarget = lastTrigger?.getClientRects().length
                ? lastTrigger
                : app.querySelector('.yl-chapter[aria-current="true"]');
            focusTarget?.focus({ preventScroll: true });
        });
    }

    const openFromHash = () => {
        if (location.hash.toLowerCase() === '#download') openers[0]?.click();
    };
    window.addEventListener('hashchange', openFromHash);
    openFromHash();

    const foot = document.getElementById('yl-foot');
    const footToggle = foot?.querySelector('[data-foot-toggle]');
    if (foot) {
        const syncFootReserve = () => {
            app.style.setProperty('--yl-foot-real', `${Math.ceil(foot.getBoundingClientRect().height)}px`);
        };
        syncFootReserve();
        if ('ResizeObserver' in window) new ResizeObserver(syncFootReserve).observe(foot);
        else window.addEventListener('resize', syncFootReserve, { passive: true });
    }
    if (foot && footToggle) {
        const footLabel = footToggle.querySelector('[data-foot-label]') || footToggle.firstChild;
        footToggle.addEventListener('click', () => {
            const open = foot.classList.toggle('is-open');
            footToggle.setAttribute('aria-expanded', open ? 'true' : 'false');
            if (footLabel) footLabel.textContent = open ? '收起链接' : '茶舍链接';
        });
        document.addEventListener('keydown', (event) => {
            if (event.key === 'Escape' && foot.classList.contains('is-open')) {
                foot.classList.remove('is-open');
                footToggle.setAttribute('aria-expanded', 'false');
                if (footLabel) footLabel.textContent = '茶舍链接';
                footToggle.focus({ preventScroll: true });
            }
        });
    }
}
