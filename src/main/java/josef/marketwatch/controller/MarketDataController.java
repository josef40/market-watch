package josef.marketwatch.controller;

import josef.marketwatch.dto.MarketDtos.MarketChartsResponse;
import josef.marketwatch.service.MarketDataService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/market")
@RequiredArgsConstructor
public class MarketDataController {

    private final MarketDataService marketDataService;

    @GetMapping("/charts")
    public MarketChartsResponse getCharts(
        @RequestParam String symbols,
        @RequestParam(defaultValue = "100") int days
    ) {
        return marketDataService.getCharts(parseSymbols(symbols), days);
    }

    @PostMapping("/sync")
    public MarketChartsResponse syncCharts(
        @RequestParam String symbols,
        @RequestParam(defaultValue = "100") int days
    ) {
        return marketDataService.syncSymbols(parseSymbols(symbols), days);
    }

    private static List<String> parseSymbols(String symbols) {
        if (symbols == null || symbols.isBlank()) {
            return List.of();
        }
        return Arrays.stream(symbols.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();
    }
}
