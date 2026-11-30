(() => {
    const gridEl = document.getElementById('holidays-calendar-grid');
    if (!gridEl) return;

    const yearLabelBtn = document.getElementById('holidays-year');
    const btnPrevYear = document.getElementById('btn-prev-year');
    const btnNextYear = document.getElementById('btn-next-year');

    const MONTH_NAMES = [
        'January', 'February', 'March', 'April', 'May', 'June',
        'July', 'August', 'September', 'October', 'November', 'December'
    ];
    const WEEKDAY_SHORT = ['Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa', 'Su'];

    function toIsoDate(date) {
        const y = date.getFullYear();
        const m = String(date.getMonth() + 1).padStart(2, '0');
        const d = String(date.getDate()).padStart(2, '0');
        return `${y}-${m}-${d}`;
    }

    function nthWeekdayOfMonth(year, monthIndex, weekday, nth) {
        const firstDay = new Date(year, monthIndex, 1).getDay();
        const offset = (weekday - firstDay + 7) % 7;
        const day = 1 + offset + (nth - 1) * 7;
        return new Date(year, monthIndex, day);
    }

    function lastWeekdayOfMonth(year, monthIndex, weekday) {
        const lastDayDate = new Date(year, monthIndex + 1, 0);
        const lastDay = lastDayDate.getDate();
        const lastWeekday = lastDayDate.getDay();
        const offset = (lastWeekday - weekday + 7) % 7;
        return new Date(year, monthIndex, lastDay - offset);
    }

    // Meeus/Jones/Butcher Gregorian Easter algorithm
    function easterSunday(year) {
        const a = year % 19;
        const b = Math.floor(year / 100);
        const c = year % 100;
        const d = Math.floor(b / 4);
        const e = b % 4;
        const f = Math.floor((b + 8) / 25);
        const g = Math.floor((b - f + 1) / 3);
        const h = (19 * a + b - d - g + 15) % 30;
        const i = Math.floor(c / 4);
        const k = c % 4;
        const l = (32 + 2 * e + 2 * i - h - k) % 7;
        const m = Math.floor((a + 11 * h + 22 * l) / 451);
        const month = Math.floor((h + l - 7 * m + 114) / 31) - 1;
        const day = ((h + l - 7 * m + 114) % 31) + 1;
        return new Date(year, month, day);
    }

    function observedFixedHoliday(year, monthIndex, day, name) {
        const actual = new Date(year, monthIndex, day);
        const dow = actual.getDay();
        if (dow === 6) {
            if (monthIndex === 0 && day === 1) {
                return null;
            }
            return {
                date: new Date(year, monthIndex, day - 1),
                name: `${name} (Observed)`,
                type: 'holiday'
            };
        }
        if (dow === 0) {
            return {
                date: new Date(year, monthIndex, day + 1),
                name: `${name} (Observed)`,
                type: 'holiday'
            };
        }
        return { date: actual, name, type: 'holiday' };
    }

    function getUsMarketHolidays(year) {
        const holidays = [];
        const add = (item) => {
            if (item) holidays.push(item);
        };

        // 1. New Year's Day (Jan 1)
        add(observedFixedHoliday(year, 0, 1, "New Year's Day"));

        // 2. Martin Luther King Jr. Day (3rd Monday in Jan)
        add({
            date: nthWeekdayOfMonth(year, 0, 1, 3),
            name: 'Martin Luther King Jr. Day',
            type: 'holiday'
        });

        // 3. Presidents' Day (3rd Monday in Feb)
        add({
            date: nthWeekdayOfMonth(year, 1, 1, 3),
            name: "Presidents' Day",
            type: 'holiday'
        });

        // 4. Good Friday (Friday before Easter Sunday)
        const easter = easterSunday(year);
        add({
            date: new Date(easter.getFullYear(), easter.getMonth(), easter.getDate() - 2),
            name: 'Good Friday',
            type: 'holiday'
        });

        // 5. Memorial Day (Last Monday in May)
        add({
            date: lastWeekdayOfMonth(year, 4, 1),
            name: 'Memorial Day',
            type: 'holiday'
        });

        // 6. Juneteenth (Jun 19)
        if (year >= 2022) {
            add(observedFixedHoliday(year, 5, 19, 'Juneteenth'));
        }

        // 7. Independence Day (Jul 4) + Early close on Jul 3 when Jul 4 is Tue-Fri
        const july4 = new Date(year, 6, 4);
        const july4Dow = july4.getDay();
        if (july4Dow >= 2 && july4Dow <= 5) {
            add({
                date: new Date(year, 6, 3),
                name: 'Day Before Independence Day',
                type: 'early-close'
            });
        }
        add(observedFixedHoliday(year, 6, 4, 'Independence Day'));

        // 8. Labor Day (1st Monday in Sep)
        add({
            date: nthWeekdayOfMonth(year, 8, 1, 1),
            name: 'Labor Day',
            type: 'holiday'
        });

        // 9. Thanksgiving Day (4th Thursday in Nov) + Black Friday early close
        const thanksgiving = nthWeekdayOfMonth(year, 10, 4, 4);
        add({
            date: thanksgiving,
            name: 'Thanksgiving Day',
            type: 'holiday'
        });
        add({
            date: new Date(thanksgiving.getFullYear(), thanksgiving.getMonth(), thanksgiving.getDate() + 1),
            name: 'Day After Thanksgiving',
            type: 'early-close'
        });

        // 10. Christmas Eve early close (when Dec 25 is Tue-Fri) + Christmas Day (Dec 25)
        const christmas = new Date(year, 11, 25);
        const christmasDow = christmas.getDay();
        if (christmasDow >= 2 && christmasDow <= 5) {
            add({
                date: new Date(year, 11, 24),
                name: 'Christmas Eve',
                type: 'early-close'
            });
        }
        add(observedFixedHoliday(year, 11, 25, 'Christmas Day'));

        // Next year's New Year's Day observed on Dec 31 if Jan 1 of next year is Saturday
        if (new Date(year + 1, 0, 1).getDay() === 6) {
            add({
                date: new Date(year, 11, 31),
                name: "New Year's Day (Observed)",
                type: 'holiday'
            });
        }

        return holidays;
    }

    function renderCalendar(year, today, holidayMap) {
        const todayIso = toIsoDate(today);
        const currentMonth = today.getFullYear() === year ? today.getMonth() : -1;
        const fragment = document.createDocumentFragment();

        for (let month = 0; month < 12; month++) {
            const card = document.createElement('section');
            card.className = 'month-card';
            if (month === currentMonth) {
                card.classList.add('is-current-month');
            }

            const title = document.createElement('h2');
            title.className = 'month-title';
            title.textContent = MONTH_NAMES[month];
            card.appendChild(title);

            const weekdaysRow = document.createElement('div');
            weekdaysRow.className = 'month-weekdays';
            WEEKDAY_SHORT.forEach((wd) => {
                const wdEl = document.createElement('span');
                wdEl.className = 'month-weekday';
                wdEl.textContent = wd;
                weekdaysRow.appendChild(wdEl);
            });
            card.appendChild(weekdaysRow);

            const daysGrid = document.createElement('div');
            daysGrid.className = 'month-days';

            const firstDow = (new Date(year, month, 1).getDay() + 6) % 7;
            const daysInMonth = new Date(year, month + 1, 0).getDate();

            for (let i = 0; i < firstDow; i++) {
                const emptyEl = document.createElement('span');
                emptyEl.className = 'day-cell is-empty';
                daysGrid.appendChild(emptyEl);
            }

            for (let day = 1; day <= daysInMonth; day++) {
                const dateObj = new Date(year, month, day);
                const iso = toIsoDate(dateObj);
                const holiday = holidayMap.get(iso);

                const cell = document.createElement('span');
                cell.className = 'day-cell';
                cell.textContent = String(day);

                const tooltipParts = [
                    dateObj.toLocaleDateString('en-US', {
                        weekday: 'short',
                        month: 'short',
                        day: 'numeric',
                        year: 'numeric'
                    })
                ];

                if (holiday && holiday.type === 'early-close') {
                    cell.classList.add('is-early-close');
                    tooltipParts.push(`${holiday.name} (Early Close 1:00 PM ET)`);
                } else if (holiday) {
                    cell.classList.add('is-holiday');
                    tooltipParts.push(`${holiday.name} (Closed)`);
                } else {
                    cell.classList.add('is-trading-day');
                }

                if (iso === todayIso) {
                    cell.classList.add('is-today');
                    tooltipParts.push('Today');
                }

                const tooltipText = tooltipParts.join(' • ');
                cell.title = tooltipText;
                cell.setAttribute('aria-label', tooltipText);
                cell.dataset.tooltip = tooltipText;

                daysGrid.appendChild(cell);
            }

            card.appendChild(daysGrid);
            fragment.appendChild(card);
        }

        gridEl.replaceChildren(fragment);
    }

    const now = new Date();
    const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    const currentYear = today.getFullYear();
    let selectedYear = currentYear;

    function renderYear(year) {
        selectedYear = year;
        if (yearLabelBtn) {
            yearLabelBtn.textContent = String(year);
        }
        const holidays = getUsMarketHolidays(year);
        const holidayMap = new Map(holidays.map((h) => [toIsoDate(h.date), h]));
        renderCalendar(year, today, holidayMap);
    }

    if (btnPrevYear) {
        btnPrevYear.addEventListener('click', () => renderYear(selectedYear - 1));
    }
    if (btnNextYear) {
        btnNextYear.addEventListener('click', () => renderYear(selectedYear + 1));
    }
    if (yearLabelBtn) {
        yearLabelBtn.addEventListener('click', () => renderYear(currentYear));
    }

    renderYear(currentYear);
})();
