# 📊 Market Watch

A Spring Boot app that tracks US stock market sentiment, indices, sectors, and holidays.

## 🧬 Architecture
* **Frontend:** HTML, CSS, JavaScript
* **Backend:** Spring Boot 4.2.0
* **Database:** PostgreSQL

## 🔧 Prerequisites
* `JDK 25+`
* `Maven 3.x`

## 📐 Project Structure
```
market-watch/
├── src/
│   └── main/
│       ├── java/
│       │   └── josef/
│       │       └── marketwatch/
│       │           ├── config/
│       │           │   └── WebConfig.java
│       │           ├── controller/
│       │           │   ├── AppController.java
│       │           │   └── MarketDataController.java
│       │           ├── dto/
│       │           │   ├── MarketDtos.java
│       │           │   └── SentimentDtos.java
│       │           ├── model/
│       │           │   ├── ApiCallLog.java
│       │           │   ├── AppState.java
│       │           │   ├── DailyBar.java
│       │           │   ├── EtfDailyBar.java
│       │           │   ├── MarketBreadth.java
│       │           │   └── StockTicker.java
│       │           ├── repository/
│       │           │   ├── ApiCallLogRepository.java
│       │           │   ├── AppStateRepository.java
│       │           │   ├── EtfDailyBarRepository.java
│       │           │   ├── MarketBreadthRepository.java
│       │           │   └── StockTickerRepository.java
│       │           ├── service/
│       │           │   ├── AppService.java
│       │           │   ├── MarketDataService.java
│       │           │   ├── MassiveClient.java
│       │           │   ├── RateLimitService.java
│       │           │   ├── SentimentService.java
│       │           │   └── TwelveDataClient.java
│       │           └── App.java
│       └── resources/
│           ├── static/
│           │   ├── favicon.png
│           │   ├── favicon.svg
│           │   ├── holidays.html
│           │   ├── holidays.js
│           │   ├── indicies.html
│           │   ├── market-charts.js
│           │   ├── script.js
│           │   ├── sectors.html
│           │   ├── sentiment.html
│           │   └── style.css
│           └── application.properties
├── pom.xml
└── README.md
```

## 🚀 Getting Started
1. Create a PostgreSQL database called `marketwatch` and get API keys from [Twelve Data](https://twelvedata.com) and [Massive](https://massive.com).
2. Create a `.env` file in the root folder and add your credentials:
   ```env
   TWELVEDATA_API_KEY=your_twelvedata_key
   MASSIVE_API_KEY=your_massive_key
   DB_USER=your_postgres_username
   DB_PASSWORD=your_postgres_password
   ```
3. Run `App.java`
4. Open **http://localhost:8080**
