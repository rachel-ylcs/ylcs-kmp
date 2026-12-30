const foot = document.getElementById('yl-foot');
const footToggle = foot?.querySelector('[data-foot-toggle]');
if (foot && footToggle) {
    const label = footToggle.querySelector('[data-foot-label]') || footToggle.firstChild;
    const sync = (open) => {
        foot.classList.toggle('is-open', open);
        footToggle.setAttribute('aria-expanded', open ? 'true' : 'false');
        if (label) label.textContent = open ? '收起链接' : '茶舍链接';
    };
    footToggle.addEventListener('click', () => sync(!foot.classList.contains('is-open')));
    document.addEventListener('keydown', (event) => {
        if (event.key === 'Escape' && foot.classList.contains('is-open')) {
            sync(false);
            footToggle.focus({ preventScroll: true });
        }
    });
}

const header = document.querySelector('.yl-top--page');
if (header) {
    const onScroll = () => header.classList.toggle('is-scrolled', window.scrollY > 14);
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
}

const revealItems = Array.from(document.querySelectorAll('.yl-doc__section, .yl-role, .yl-join'));
if (revealItems.length) {
    const motionOff = document.documentElement.classList.contains('yl-motion-off');
    if (motionOff || !('IntersectionObserver' in window)) {
        revealItems.forEach((item) => item.classList.add('is-visible'));
    } else {
        const observer = new IntersectionObserver((entries) => {
            entries.forEach((entry) => {
                if (entry.isIntersecting) {
                    entry.target.classList.add('is-visible');
                    observer.unobserve(entry.target);
                }
            });
        }, { rootMargin: '0px 0px -8% 0px', threshold: 0.08 });
        revealItems.forEach((item) => observer.observe(item));
    }
}
