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
        │           │   └── AppController.java
        │           ├── dto/
        │           │   └── SentimentDtos.java
        │           ├── model/
        │           │   ├── ApiCallLog.java
        │           │   ├── AppState.java
        │           │   ├── DailyBar.java
        │           │   ├── MarketBreadth.java
        │           │   └── StockTicker.java
        │           ├── repository/
        │           │   ├── ApiCallLogRepository.java
        │           │   ├── AppStateRepository.java
        │           │   ├── MarketBreadthRepository.java
        │           │   └── StockTickerRepository.java
        │           ├── service/
        │           │   ├── AppService.java
        │           │   ├── MassiveClient.java
        │           │   ├── RateLimitService.java
        │           │   └── SentimentService.java
        │           └── App.java
        └── resources/
            └── static/
                ├── holidays.html
                ├── indicies.html
                ├── script.js
                ├── sectors.html
                ├── sentiment.html
                └── style.css
```

## 🚀 Getting Started
1. Run `App.java`
2. Open **http://localhost:8080**