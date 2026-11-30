# 📊 Market Watch

...

## 🧬 Architecture
* **Frontend:** HTML, CSS, JavaScript
* **Backend:** Spring Boot 4.2.0

## 🔧 Prerequisites
* `JDK 25+`
* `Maven 3.x`

## 📐 Project Structure
```
market-watch/
└── src/
    └── main/
        ├── java/
        │   └── josef/
        │       └── marketwatch/
        │           ├── config/
        │           │   └── WebConfig.java
        │           ├── controller/
        │           │   ├── AppController.java
        │           │   └── MarketDataController.java
        │           ├── dto/
        │           │   ├── MarketDtos.java
        │           │   └── SentimentDtos.java
        │           ├── model/
        │           │   ├── ApiCallLog.java
        │           │   ├── AppState.java
        │           │   ├── DailyBar.java
        │           │   ├── EtfDailyBar.java
        │           │   ├── MarketBreadth.java
        │           │   └── StockTicker.java
        │           ├── repository/
        │           │   ├── ApiCallLogRepository.java
        │           │   ├── AppStateRepository.java
        │           │   ├── EtfDailyBarRepository.java
        │           │   ├── MarketBreadthRepository.java
        │           │   └── StockTickerRepository.java
        │           ├── service/
        │           │   ├── AppService.java
        │           │   ├── MarketDataService.java
        │           │   ├── MassiveClient.java
        │           │   ├── RateLimitService.java
        │           │   ├── SentimentService.java
        │           │   └── TwelveDataClient.java
        │           └── App.java
        └── resources/
            └── static/
                ├── holidays.html
                ├── holidays.js
                ├── indicies.html
                ├── market-charts.js
                ├── script.js
                ├── sectors.html
                ├── sentiment.html
                └── style.css
```

## 🚀 Getting Started
1. Run `App.java`
2. Open **http://localhost:8080**