package josef.marketwatch.controller;

import josef.marketwatch.dto.SentimentDtos.FillResponse;
import josef.marketwatch.dto.SentimentDtos.SentimentPageData;
import josef.marketwatch.service.SentimentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sentiment")
@RequiredArgsConstructor
public class AppController {

    private final SentimentService sentimentService;

    @GetMapping
    public SentimentPageData getSentiment(@RequestParam(defaultValue = "90") int limit) {
        return sentimentService.getPageData(limit);
    }

    @PostMapping("/fill-new")
    public FillResponse fillNew(@RequestParam(defaultValue = "90") int limit) {
        return sentimentService.fillNew(limit);
    }

    @PostMapping("/fill-old")
    public FillResponse fillOld(@RequestParam(defaultValue = "90") int limit) {
        return sentimentService.fillOld(limit);
    }
}
