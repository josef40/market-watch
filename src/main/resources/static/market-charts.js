(() => {
    const grid = document.getElementById('market-charts-grid');
    if (!grid) return;

    const pageType = grid.dataset.page;
    const btnSync = document.getElementById('btn-sync-market');
    const rateBadge = document.getElementById('market-rate-badge');
    const cooldownTimer = document.getElementById('market-cooldown-timer');
    const daysSelect = document.getElementById('market-chart-days');
    const statusEl = document.getElementById('market-status');

    const INDICES = [
        {
            symbol: 'SPY',
            name: 'SPDR S&P 500 ETF',
            description: 'Tracks the S&P 500 large-cap US equity index.'
        },
        {
            symbol: 'QQQ',
            name: 'Invesco QQQ Trust',
            description: 'Tracks the Nasdaq-100 index of leading non-financial companies.'
        },
        {
            symbol: 'IWM',
            name: 'iShares Russell 2000 ETF',
            description: 'Tracks the Russell 2000 small-cap US equity index.'
        }
    ];

    const SECTORS = [
        {
            symbol: 'XLK',
            name: 'Information Technology',
            description: 'Software, hardware, semiconductors, and IT services.'
        },
        {
            symbol: 'XLC',
            name: 'Communication Services',
            description: 'Telecom carriers, media, entertainment, and interactive media.'
        },
        {
            symbol: 'XLV',
            name: 'Health Care',
            description: 'Pharmaceuticals, biotechnology, medical devices, and healthcare providers.'
        },
        {
            symbol: 'XLY',
            name: 'Consumer Discretionary',
            description: 'Non-essential goods and services like autos, retail, travel, and leisure.'
        },
        {
            symbol: 'XLP',
            name: 'Consumer Staples',
            description: 'Everyday essentials like food, beverages, and household items.'
        },
        {
            symbol: 'XLF',
            name: 'Financials',
            description: 'Banks, insurance, asset managers, and financial services.'
        },
        {
            symbol: 'XLRE',
            name: 'Real Estate',
            description: 'Property development, management, and REITs.'
        },
        {
            symbol: 'XLE',
            name: 'Energy',
            description: 'Oil, gas, fuels, and energy equipment/services.'
        },
        {
            symbol: 'XLB',
            name: 'Materials',
            description: 'Chemicals, metals, mining, construction materials, and packaging.'
        },
        {
            symbol: 'XLU',
            name: 'Utilities',
            description: 'Electric, gas, and water providers.'
        },
        {
            symbol: 'XLI',
            name: 'Industrials',
            description: 'Aerospace, defense, machinery, construction, and transportation.'
        }
    ];

    const isIndices = pageType === 'indices';
    const items = pageType === 'sectors' ? SECTORS : INDICES;
    const symbolsParam = items.map(item => item.symbol).join(',');

    let isSyncing = false;
    let remainingCalls = 8;
    let maxCalls = 8;
    let cooldownSeconds = 0;
    let countdownInterval = null;

    const chartInstances = {};

    function setStatus(text, isError = false, isUpToDate = false) {
        statusEl.textContent = text || '';
        statusEl.classList.toggle('error', isError);
        statusEl.classList.toggle('up-to-date', isUpToDate && !isError);
    }

    function updateSyncButton() {
        btnSync.disabled = isSyncing || remainingCalls <= 0;
    }

    const sectorsRefTbody = document.getElementById('sectors-reference-tbody');

    function renderSectorsTable() {
        if (!sectorsRefTbody || isIndices) return;
        sectorsRefTbody.innerHTML = SECTORS.map(item => `
            <tr>
                <td>${item.symbol}</td>
                <td>${item.name}</td>
                <td>${item.description}</td>
            </tr>
        `).join('');
    }

    function buildCards() {
        grid.innerHTML = items.map(item => `
            <article class="etf-card" id="card-${item.symbol}">
                <div class="etf-card-header">
                    <div class="etf-title-group">
                        <span class="etf-symbol">${item.symbol}</span>
                        ${isIndices ? '' : `<span class="etf-name">${item.name}</span>`}
                    </div>
                </div>
                <div class="etf-chart-wrap">
                    <div class="etf-chart" id="chart-${item.symbol}"></div>
                    <div class="etf-chart-empty" id="empty-${item.symbol}">No data yet</div>
                </div>
            </article>
        `).join('');

        if (typeof LightweightCharts === 'undefined') {
            setStatus('Lightweight Charts library failed to load.', true);
            return;
        }

        items.forEach(item => {
            const container = document.getElementById(`chart-${item.symbol}`);
            if (!container) return;

            const chart = LightweightCharts.createChart(container, {
                layout: {
                    background: { type: 'solid', color: '#111622' },
                    textColor: '#94a3b8',
                    fontFamily: "'Inter', sans-serif",
                    fontSize: 11,
                    attributionLogo: false,
                },
                grid: {
                    vertLines: { visible: false },
                    horzLines: { visible: false },
                },
                rightPriceScale: {
                    visible: false,
                    borderColor: '#2a3346',
                    scaleMargins: { top: 0.08, bottom: 0.08 },
                },
                timeScale: {
                    visible: false,
                    borderColor: '#2a3346',
                    timeVisible: false,
                },
                crosshair: {
                    mode: LightweightCharts.CrosshairMode.Normal,
                },
                handleScale: false,
                handleScroll: false,
                localization: {
                    priceFormatter: (p) => p.toFixed(2),
                },
            });

            const candleSeries = chart.addCandlestickSeries({
                upColor: '#10b981',
                downColor: '#ef4444',
                borderVisible: false,
                wickUpColor: '#10b981',
                wickDownColor: '#ef4444',
                priceLineVisible: false,
                lastValueVisible: false,
            });

            const resizeObserver = new ResizeObserver(() => {
                if (container.clientWidth > 0 && container.clientHeight > 0) {
                    chart.applyOptions({
                        width: container.clientWidth,
                        height: container.clientHeight,
                    });
                }
            });
            resizeObserver.observe(container);

            chartInstances[item.symbol] = { chart, candleSeries };
        });
    }

    function renderRateLimit(data) {
        remainingCalls = data.remainingCalls ?? 8;
        maxCalls = data.maxCallsPerMinute ?? 8;
        cooldownSeconds = data.secondsUntilNextCall ?? 0;
        rateBadge.textContent = `${remainingCalls} / ${maxCalls} calls left`;

        if (countdownInterval) {
            clearInterval(countdownInterval);
            countdownInterval = null;
        }

        const hasStale = Array.isArray(data.staleSymbols) && data.staleSymbols.length > 0;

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
                    if (hasStale) {
                        syncCharts();
                    } else {
                        loadCharts();
                    }
                } else {
                    cooldownTimer.textContent = `Available in ${cooldownSeconds}s`;
                }
            }, 1000);
        } else {
            cooldownTimer.hidden = true;
            cooldownTimer.classList.remove('info');
        }

        updateSyncButton();
    }

    function renderChartsData(data) {
        const seriesMap = data.series || {};

        items.forEach(item => {
            const sym = item.symbol;
            const sData = seriesMap[sym];
            const instance = chartInstances[sym];
            const priceEl = document.getElementById(`price-${sym}`);
            const changeEl = document.getElementById(`change-${sym}`);
            const emptyEl = document.getElementById(`empty-${sym}`);

            if (!sData || !sData.bars || sData.bars.length === 0) {
                if (priceEl) priceEl.textContent = '—';
                if (changeEl) {
                    changeEl.textContent = '';
                    changeEl.className = 'etf-change';
                }
                if (emptyEl) emptyEl.hidden = false;
                if (instance) {
                    instance.candleSeries.setData([]);
                    if (instance.volumeSeries) {
                        instance.volumeSeries.setData([]);
                    }
                }
                return;
            }

            if (emptyEl) emptyEl.hidden = true;

            if (priceEl && sData.latestClose !== null && sData.latestClose !== undefined) {
                priceEl.textContent = `$${sData.latestClose.toFixed(2)}`;
            }
            if (changeEl) {
                if (sData.changePercent !== null && sData.changePercent !== undefined) {
                    const pct = sData.changePercent;
                    const sign = pct >= 0 ? '+' : '';
                    changeEl.textContent = `${sign}${pct.toFixed(2)}%`;
                    changeEl.className = `etf-change ${pct >= 0 ? 'up' : 'down'}`;
                } else {
                    changeEl.textContent = '';
                    changeEl.className = 'etf-change';
                }
            }

            if (instance) {
                const candles = sData.bars.map(b => ({
                    time: b.time,
                    open: b.open,
                    high: b.high,
                    low: b.low,
                    close: b.close,
                }));
                instance.candleSeries.setData(candles);
                if (instance.volumeSeries) {
                    const volumes = sData.bars.map(b => ({
                        time: b.time,
                        value: b.volume,
                        color: b.close >= b.open ? 'rgba(16, 185, 129, 0.35)' : 'rgba(239, 68, 68, 0.35)',
                    }));
                    instance.volumeSeries.setData(volumes);
                }
                instance.chart.timeScale().fitContent();
            }
        });
    }

    async function loadCharts() {
        const days = parseInt(daysSelect.value, 10) || 200;
        try {
            const res = await fetch(`/api/market/charts?symbols=${encodeURIComponent(symbolsParam)}&days=${days}`);
            if (!res.ok) throw new Error(`HTTP ${res.status}`);
            const data = await res.json();
            renderChartsData(data);
            renderRateLimit(data);
            const isUpToDate = Array.isArray(data.staleSymbols) && data.staleSymbols.length === 0;
            setStatus(data.message || '', false, isUpToDate);
        } catch (err) {
            setStatus(`Failed to load market data: ${err.message}`, true);
        }
    }

    async function syncCharts() {
        if (isSyncing || remainingCalls <= 0) return;
        isSyncing = true;
        updateSyncButton();
        cooldownTimer.hidden = false;
        cooldownTimer.classList.add('info');
        cooldownTimer.textContent = 'Syncing...';

        const days = parseInt(daysSelect.value, 10) || 200;
        try {
            const res = await fetch(`/api/market/sync?symbols=${encodeURIComponent(symbolsParam)}&days=${days}`, {
                method: 'POST',
            });
            if (!res.ok) {
                const errText = await res.text();
                throw new Error(errText || `HTTP ${res.status}`);
            }
            const data = await res.json();
            renderChartsData(data);
            renderRateLimit(data);
            const isUpToDate = Array.isArray(data.staleSymbols) && data.staleSymbols.length === 0;
            setStatus(data.message || '', false, isUpToDate);
        } catch (err) {
            setStatus(`Sync failed: ${err.message}`, true);
        } finally {
            isSyncing = false;
            updateSyncButton();
        }
    }

    btnSync.addEventListener('click', syncCharts);
    daysSelect.addEventListener('change', loadCharts);

    renderSectorsTable();
    buildCards();
    loadCharts();
})();
