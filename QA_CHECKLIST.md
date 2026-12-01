## CapCheck QA checklist (core flows)

### Quotes + search
- Search `AAPL` and `aapl` from the Search tab.
  - Expect: non-zero price or clear “No data” / error message (never `$0.00` as a silent failure).
- Switch market to `fx`, search `EURUSD` (or a shortcut).
  - Expect: price loads and chart renders.
- Switch market to `crypto`, search `BTCUSD` (or a shortcut).
  - Expect: price loads and chart renders.

### Candlestick chart
- On the detail screen, change **Range** and **Candle** back and forth at least 10 times.
  - Expect: chart area never disappears.
  - If a fetch fails: error toast/snackbar appears and the last chart remains visible.

### Portfolio
- Add 1–3 holdings.
- Switch tabs away and back to Portfolio.
  - Expect: prices refresh without requiring pull-to-refresh.
- Verify totals:
  - If a holding’s currentPrice hasn’t loaded, totals still make sense (fallback to avgCost).

### AI portfolio analysis
- With 3–5 holdings, tap Analyze.
  - Expect: exactly one paragraph, references at least 2 tickers and a sector theme when applicable.

