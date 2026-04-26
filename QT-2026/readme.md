# Gold API Reference

---

## 1. SJC (sjc.com.vn)

**Site:** https://sjc.com.vn/gia-vang-online

| Method | URL |
|--------|-----|
| GET | `https://sjc.com.vn/GoldPrice/Services/PriceService.ashx` |

- No request parameters required

---

## 2. giavang.ai

**Site:** https://giavang.ai

### 2a. Vietnam Gold Prices by Store

| Method | URL |
|--------|-----|
| GET | `https://giavang.ai/api/gold-prices/vietnam/products` |

**Query parameter:** `?store=<value>`

| Store Name | SJC | PNJ | DOJI | Bảo Tín Minh Châu | Phú Quý | Bảo Tín Mạnh Hải | Mi Hồng | Ngọc Thẩm |
|------------|-----|-----|------|-------------------|---------|------------------|---------|-----------|

**Example:** `https://giavang.ai/api/gold-prices/vietnam/products?store=SJC`

### 2b. TradingView Prices

| Method | URL |
|--------|-----|
| POST | `https://giavang.ai/api/tradingview` |

**Request body:**
```json
{"symbols":["OANDA:XAUUSD","TVC:SILVER"]}
```

**Response:**
```json
{
  "totalCount": 2,
  "data": [
    {
      "s": "OANDA:XAUUSD",
      "d": [
        4480.67,    // price per troy ounce
        -0.3737,    // value change (decrease/increase)
        -16.809,    // % change
        -0.2212     // unknown field
      ]
    },
    {
      "s": "TVC:SILVER",
      "d": [
        70.3612,
        3.6293,
        2.4641,
        -0.2666
      ]
    }
  ]
}
```

## 3. Kitco (kitco.com)


> ⚠️ Might be blocked by Cloudflare

---
**Site:** https://www.kitco.com

### 3a. Current Precious Metals Prices

| Method | URL |
|--------|-----|
| GET | `https://api.kitco.com/api/v1/precious-metals` |

- No request parameters
- Unit: ounce

**Response fields:**

| Field | Description |
|-------|-------------|
| `Symbol` | Metal symbol (AU, AG, PT, PD) |
| `timestamp` | Price timestamp |
| `current_bid` | Current bid price |
| `total_change_pct` | Total % change |
| `total_change_amount` | Total change amount |
| `usd_change_pct` | USD % change |
| `usd_change_amount` | USD change amount |
| `trading_change_pct` | Trading % change |
| `trading_change_amount` | Trading change amount |

<details>
<summary>Sample response</summary>

```json
{
  "PreciousMetals": {
    "PM": [
      {
        "Symbol": "AU",
        "timestamp": "2026-03-23 11:32:00",
        "current_bid": "4446.2",
        "total_change_pct": "-0.97991180793729",
        "total_change_amount": "-44.00",
        "usd_change_pct": "0.36377498449439",
        "usd_change_amount": "16.334224353767098",
        "trading_change_pct": "-1.34368679243168",
        "trading_change_amount": "-60.3342243537671"
      }
    ]
  }
}
```
</details>

### 3b. Precious Metals with Currency/Unit Options

| Method | URL |
|--------|-----|
| GET | `https://proxy.kitco.com/getPM` |

**Query parameters:**

| Parameter | Description | Example |
|-----------|-------------|---------|
| `type` | Response format | `json` |
| `df` | Date from flag | `1` |
| `tf` | Time from flag | `1` |
| `symbol` | Metal symbols (comma-separated) | `AU,AG,PT,PD` |
| `currency` | Currency code | `USD` |
| `unit` | Weight unit | `OUNCE` |
| `tz` | Timezone | `America/New_York` |

**Available units:** `OUNCE`, `GRAM`, `KILO`, `TOLA`

**Example:**
```
https://proxy.kitco.com/getPM?type=json&df=1&tf=1&symbol=AU,AG,PT,PD&currency=USD&unit=OUNCE&tz=America/New_York
```

**Response fields:**

| Field | Description |
|-------|-------------|
| `Symbol` | Metal chemical symbol |
| `Currency` | Currency code |
| `Unit` | Weight unit |
| `Bid` / `Ask` / `Mid` | Bid/Ask/Mid price |
| `High` / `Low` | Day high/low |
| `Change` | Price change amount |
| `ChangePercentage` | Price change % |
| `Timestamp` | Price timestamp |

### 3c. Historical Data by Year

| Method | URL |
|--------|-----|
| GET | `https://www.kitco.com/api/proxy-historical-data?year=2026` |

### 3d. KDS Multi-Currency Prices

| Method | URL |
|--------|-----|
| GET | `https://kds2.kitco.com/getKfvalue` |

**Query parameters:**

| Parameter | Example |
|-----------|---------|
| `symbol` | `AU,AG,PT,PD` |
| `currency` | `USD,AUD,CAD,EUR,GBP,JPY,CHF,CNY,HKD,BRL,INR,MXN,RUB,ZAR` |
| `type` | `Json` |
| `apikey` | `9bnteWVi2kT13528d100c608fn0TlbC6` |
| `date` | `2026-03-20` |

**Example:**
```
https://kds2.kitco.com/getKfvalue?symbol=AU,AG,PT,PD&currency=USD,AUD,CAD,EUR,GBP,JPY,CHF,CNY,HKD,BRL,INR,MXN,RUB,ZAR&type=Json&apikey=9bnteWVi2kT13528d100c608fn0TlbC6&date=2026-03-20
```

---

## 4. gold-api.com

**Docs:** https://gold-api.com/docs

