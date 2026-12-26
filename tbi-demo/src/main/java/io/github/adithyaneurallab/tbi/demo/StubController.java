package io.github.adithyaneurallab.tbi.demo;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class StubController {

    @GetMapping("/stub/payments/{paymentId}")
    public Map<String, String> payment(@PathVariable String paymentId) throws InterruptedException {
        Thread.sleep(60);
        return Map.of("paymentId", paymentId, "status", "APPROVED");
    }
}
