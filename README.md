# Dividend Tracker (working name)

A personal Android app for dividend and income investing, built from the Portfolio Tracker app.
It installs as a separate app ("Dividends") and does not touch Portfolio Tracker.

- **Income:** forward annual, monthly and daily income, yield and yield on cost, a monthly goal, this month's paycheque, income by month (received and expected), distribution cuts and raises, the next 14 days, and where your income comes from.
- **Calendar:** pay dates and ex-dates by month, with what you received and what's expected.
- **Holdings:** every holding by income, yield, yield on cost, total return or next pay, with an income health badge (Growing, Covered or Eroding).
- **Holding detail:** "Is it paying you, or paying you back?", distribution history with cuts highlighted, your payments, the price chart, and alerts.
- **Forecast:** a snowball projection with contributions, payout change, price change, DRIP and 5, 10 or 20 years.
- **More:** Markets, Watchlist, Performance, income goal and Settings.

## Data
| Data | Source |
|---|---|
| Holdings, cost basis, dividends received | Wealthsimple via SnapTrade Personal (read-only) |
| Prices | Yahoo Finance (unofficial) or Twelve Data |
| Distribution history, frequency, rate | Yahoo Finance chart data (unofficial) |

Upcoming pay dates and ex-dates are estimated from each fund's past schedule, and the typical gap between ex-date and pay date is learned from your own payments. Background checks (about twice a day) send a notification when a distribution changes, and the day before an estimated ex-date for the holdings you choose.

## Install
Each push to `main` builds `Dividends-N.apk` under Releases. Open the release in Chrome on the phone and tap the APK. Keep this repository private, because it holds the app's signing key.
