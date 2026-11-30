(() => {
    const table = document.getElementById('sentiment-table');
    if (!table) return;

    const tbody = document.getElementById('sentiment-tbody');
    const btnFillNew = document.getElementById('btn-fill-new');
    const btnFillOld = document.getElementById('btn-fill-old');
    const btnAutoFill = document.getElementById('btn-auto-fill');
    const rateLimitBadge = document.getElementById('rate-limit-badge');
    const cooldownTimer = document.getElementById('cooldown-timer');
    const statusEl = document.getElementById('sentiment-status');
    const syncStatusEl = document.getElementById('sentiment-sync-status');
    const trackedTickersEl = document.getElementById('tracked-tickers-count');
    const chartContainer = document.getElementById('sentiment-chart');
    const chartLegend = document.getElementById('chart-legend');
    const chartDaysSelect = document.getElementById('chart-days');

    let isFetching = false;
    let autoMode = false;
    let lockedEndpoint = null;
    let remainingCalls = 5;
    let maxCalls = 5;
    let cooldownSeconds = 0;
    let countdownInterval = null;
    let latestRows = [];

    chartDaysSelect.addEventListener('change', () => {
        renderRows(latestRows);
        updateChart(latestRows);
    });

    let chart = null;
    const seriesMap = {};

    function initChart() {
        if (!chartContainer || typeof LightweightCharts === 'undefined') return;

        chart = LightweightCharts.createChart(chartContainer, {
            layout: {
                background: { type: 'solid', color: '#111622' },
                textColor: '#94a3b8',
                fontFamily: "'Inter', sans-serif",
                attributionLogo: false,
            },
            grid: {
                vertLines: { visible: false },
                horzLines: { visible: false },
            },
            rightPriceScale: {
                borderColor: '#2a3346',
                scaleMargins: { top: 0.08, bottom: 0.08 },
            },
            timeScale: {
                borderColor: '#2a3346',
                timeVisible: false,
                tickMarkFormatter: () => '',
            },
            crosshair: {
                mode: LightweightCharts.CrosshairMode.Normal,
            },
            handleScale: false,
            handleScroll: {
                mouseWheel: false,
            },
            localization: {
                priceFormatter: (p) => p.toFixed(2),
                timeFormatter: (t) => {
                    if (typeof t === 'string') return t;
                    const m = String(t.month).padStart(2, '0');
                    const d = String(t.day).padStart(2, '0');
                    return `${t.year}-${m}-${d}`;
                },
            },
        });

        const configs = [
            { key: '10', color: '#ffffff' },
            { key: '20', color: '#facc15' },
            { key: '50', color: '#ef4444' },
            { key: '200', color: '#3b82f6' },
        ];

        configs.forEach((cfg) => {
            const s = chart.addLineSeries({
                color: cfg.color,
                lineWidth: 2,
                priceLineVisible: false,
                lastValueVisible: true,
                autoscaleInfoProvider: () => ({
                    priceRange: { minValue: 0, maxValue: 1 },
                }),
            });
            seriesMap[cfg.key] = s;
        });

        if (chartLegend) {
            chartLegend.querySelectorAll('.legend-item').forEach(btn => {
                btn.addEventListener('click', () => {
                    const key = btn.dataset.series;
                    const s = seriesMap[key];
                    if (!s) return;
                    const active = btn.classList.toggle('active');
                    s.applyOptions({ visible: active });
                });
            });
        }

        const resizeObserver = new ResizeObserver(() => {
            if (chart && chartContainer.clientWidth > 0 && chartContainer.clientHeight > 0) {
                chart.applyOptions({
                    width: chartContainer.clientWidth,
                    height: chartContainer.clientHeight,
                });
            }
        });
        resizeObserver.observe(chartContainer);
    }

    function updateChart(rows) {
        if (!chart) return;
        const limit = parseInt(chartDaysSelect.value, 10) || 200;
        const sliced = (rows || []).slice(0, limit);
        const ascending = [...sliced].reverse();
        const toSeriesData = (aboveKey, totalKey) => ascending
            .filter(r => r[totalKey] > 0)
            .map(r => ({
                time: r.date,
                value: Number((r[aboveKey] / r[totalKey]).toFixed(2)),
            }));

        seriesMap['10'].setData(toSeriesData('above10', 'total10'));
        seriesMap['20'].setData(toSeriesData('above20', 'total20'));
        seriesMap['50'].setData(toSeriesData('above50', 'total50'));
        seriesMap['200'].setData(toSeriesData('above200', 'total200'));
        chart.timeScale().fitContent();
    }

    initChart();

    function updateButtons() {
        const disabled = isFetching || (!autoMode && remainingCalls <= 0);
        btnFillNew.disabled = disabled;
        btnFillOld.disabled = disabled;
        btnFillNew.classList.toggle('locked', lockedEndpoint === '/api/sentiment/fill-new');
        btnFillOld.classList.toggle('locked', lockedEndpoint === '/api/sentiment/fill-old');
        btnFillNew.classList.toggle('dimmed', lockedEndpoint !== null && lockedEndpoint !== '/api/sentiment/fill-new');
        btnFillOld.classList.toggle('dimmed', lockedEndpoint !== null && lockedEndpoint !== '/api/sentiment/fill-old');
        btnAutoFill.classList.toggle('active', autoMode);
    }

    function renderRateLimit(rateLimit) {
        if (!rateLimit) return;
        if (trackedTickersEl && rateLimit.totalTrackedTickers > 0) {
            trackedTickersEl.textContent = rateLimit.totalTrackedTickers.toLocaleString();
        }
        remainingCalls = rateLimit.remainingCalls;
        maxCalls = rateLimit.maxCallsPerMinute;
        cooldownSeconds = rateLimit.secondsUntilNextCall || 0;

        rateLimitBadge.textContent = `${remainingCalls} / ${maxCalls} calls left`;

        if (countdownInterval) {
            clearInterval(countdownInterval);
            countdownInterval = null;
        }

        if (remainingCalls <= 0 && cooldownSeconds > 0) {
            cooldownTimer.hidden = false;
            cooldownTimer.classList.remove('info');
            cooldownTimer.textContent = `Available in ${cooldownSeconds}s`;
            countdownInterval = setInterval(() => {
                cooldownSeconds -= 1;
                if (cooldownSeconds <= 0) {
                    clearInterval(countdownInterval);
                    countdownInterval = null;
                    cooldownTimer.hidden = true;
                    loadSentiment();
                } else {
                    cooldownTimer.textContent = `Available in ${cooldownSeconds}s`;
                }
            }, 1000);
        } else {
            cooldownTimer.hidden = true;
            cooldownTimer.classList.remove('info');
            if (remainingCalls < maxCalls) {
                countdownInterval = setTimeout(() => {
                    loadSentiment(true);
                }, 2000);
            } else if (autoMode && lockedEndpoint && !isFetching) {
                triggerFill(lockedEndpoint);
            }
        }

        updateButtons();
    }

    function formatCell(above, total) {
        if (!total || total <= 0) {
            return '<td class="cell-muted">—</td>';
        }
        const ratio = above / total;
        const colorClass = ratio >= 0.5 ? 'cell-above' : 'cell-below';
        const decText = ratio.toFixed(2);
        const tooltip = `${above.toLocaleString()} / ${total.toLocaleString()}`;
        return `<td class="${colorClass}" title="${tooltip}"><span class="cell-dec">${decText}</span></td>`;
    }

    function renderRows(rows) {
        const limit = parseInt(chartDaysSelect.value, 10) || 200;
        const visibleRows = (rows || []).slice(0, limit);
        if (visibleRows.length === 0) {
            tbody.innerHTML = '<tr><td colspan="5" class="empty-cell">No data yet. Click "Fill New" or "Fill Old" to fetch US stock data.</td></tr>';
            return;
        }

        tbody.innerHTML = visibleRows.map(row => `
            <tr>
                <td>${row.date}</td>
                ${formatCell(row.above10, row.total10)}
                ${formatCell(row.above20, row.total20)}
                ${formatCell(row.above50, row.total50)}
                ${formatCell(row.above200, row.total200)}
            </tr>
        `).join('');
    }

    function setStatus(text, isError = false) {
        statusEl.textContent = text || '';
        statusEl.classList.toggle('error', isError);
    }

    function getLatestCompletedWeekdayNy() {
        const nyDateStr = new Intl.DateTimeFormat('en-CA', {
            timeZone: 'America/New_York',
            year: 'numeric',
            month: '2-digit',
            day: '2-digit'
        }).format(new Date());
        const [y, m, d] = nyDateStr.split('-').map(Number);
        const dt = new Date(Date.UTC(y, m - 1, d - 1));
        while (dt.getUTCDay() === 0 || dt.getUTCDay() === 6) {
            dt.setUTCDate(dt.getUTCDate() - 1);
        }
        return dt.toISOString().slice(0, 10);
    }

    function updateSyncStatus(rateLimit, overrideMessage = null) {
        if (!syncStatusEl) return;
        syncStatusEl.classList.remove('up-to-date', 'error');
        if (overrideMessage) {
            syncStatusEl.textContent = overrideMessage;
            if (overrideMessage.toLowerCase().includes('up to date')) {
                syncStatusEl.classList.add('up-to-date');
            }
            return;
        }
        if (!rateLimit || !rateLimit.newestDate) {
            syncStatusEl.textContent = 'Needs sync.';
            return;
        }
        const target = getLatestCompletedWeekdayNy();
        if (rateLimit.newestDate >= target) {
            syncStatusEl.textContent = 'Up to date.';
            syncStatusEl.classList.add('up-to-date');
        } else {
            syncStatusEl.textContent = 'Needs sync.';
        }
    }

    function buildSummaryStatus(rateLimit) {
        if (!rateLimit || rateLimit.tradingDaysCount === 0) return '';
        return `${rateLimit.tradingDaysCount} / 400 days (${rateLimit.oldestDate} → ${rateLimit.newestDate})`;
    }

    async function loadSentiment(rateLimitOnly = false) {
        try {
            const res = await fetch('/api/sentiment?limit=500');
            if (!res.ok) throw new Error(`HTTP ${res.status}`);
            const data = await res.json();
            renderRateLimit(data.rateLimit);
            if (!rateLimitOnly) {
                latestRows = data.rows || [];
                renderRows(latestRows);
                updateChart(latestRows);
                setStatus(buildSummaryStatus(data.rateLimit));
                updateSyncStatus(data.rateLimit);
            }
        } catch (err) {
            if (!rateLimitOnly) {
                setStatus(`Failed to load sentiment data: ${err.message}`, true);
            }
        }
    }

    async function triggerFill(endpoint) {
        if (isFetching || remainingCalls <= 0) return;
        isFetching = true;
        updateButtons();
        cooldownTimer.hidden = false;
        cooldownTimer.classList.add('info');
        cooldownTimer.textContent = 'Fetching...';

        try {
            const res = await fetch(`${endpoint}?limit=500`, { method: 'POST' });
            if (!res.ok) {
                const errText = await res.text();
                throw new Error(errText || `HTTP ${res.status}`);
            }
            const data = await res.json();
            latestRows = data.rows || [];
            renderRateLimit(data.rateLimit);
            renderRows(latestRows);
            updateChart(latestRows);
            setStatus(buildSummaryStatus(data.rateLimit));
            if (data.callsMade === 0 && data.rateLimit.remainingCalls > 0) {
                lockedEndpoint = null;
                autoMode = false;
                updateSyncStatus(data.rateLimit, data.message);
            } else {
                updateSyncStatus(data.rateLimit);
            }
        } catch (err) {
            lockedEndpoint = null;
            autoMode = false;
            setStatus(`Update failed: ${err.message}`, true);
            await loadSentiment();
        } finally {
            isFetching = false;
            updateButtons();
        }
    }

    function handleFillClick(endpoint) {
        if (autoMode) {
            lockedEndpoint = (lockedEndpoint === endpoint) ? null : endpoint;
            updateButtons();
            if (!lockedEndpoint) return;
        }
        if (!isFetching && remainingCalls > 0) {
            triggerFill(endpoint);
        }
    }

    btnFillNew.addEventListener('click', () => handleFillClick('/api/sentiment/fill-new'));
    btnFillOld.addEventListener('click', () => handleFillClick('/api/sentiment/fill-old'));
    btnAutoFill.addEventListener('click', () => {
        autoMode = !autoMode;
        if (!autoMode) {
            lockedEndpoint = null;
        }
        updateButtons();
    });

    loadSentiment();
})();
