{
    const year = new Date().getFullYear();
    for (const endYear of document.querySelectorAll('[data-copyright-end-year]')) {
        endYear.textContent = `-${year}`;
    }
}
