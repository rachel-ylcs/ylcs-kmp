export function setupCalendar(app) {
    const label = app.querySelector('[data-calendar-month]');
    const days = app.querySelector('[data-calendar-days]');
    if (!label || !days) return;

    const today = new Date();
    const year = today.getFullYear();
    const month = today.getMonth();
    const currentDay = today.getDate();
    const leadingCells = (new Date(year, month, 1).getDay() + 6) % 7;
    const lastDay = new Date(year, month + 1, 0).getDate();
    const monthKey = `${year}-${String(month + 1).padStart(2, '0')}`;
    label.dateTime = monthKey;
    label.textContent = `${year}年${month + 1}月`;

    const rows = document.createDocumentFragment();
    for (let firstDay = 1 - leadingCells; firstDay <= lastDay; firstDay += 7) {
        const week = rows.appendChild(document.createElement('tr'));
        for (let column = 0; column < 7; column++) {
            const day = firstDay + column;
            const cell = week.insertCell();
            if (day < 1 || day > lastDay) continue;
            const date = cell.appendChild(document.createElement('time'));
            date.dateTime = `${monthKey}-${String(day).padStart(2, '0')}`;
            date.textContent = String(day);
            if (day === currentDay) date.setAttribute('aria-current', 'date');
        }
    }
    days.replaceChildren(rows);
}
