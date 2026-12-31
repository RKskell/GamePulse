package dev.gamepulse.controller;

import dev.gamepulse.dto.DeliveryQueue;
import dev.gamepulse.service.DeliveryQueueService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
public class DeliveryQueueController {
    private final DeliveryQueueService queue;

    public DeliveryQueueController(DeliveryQueueService queue) {
        this.queue = queue;
    }

    @GetMapping("/settings/notifications/queue")
    public String page(@RequestParam(required = false) DeliveryQueue.Scope scope,
                       @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
                       Model model, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        model.addAttribute("queue", queue.inspect(scope, page, 20));
        return "delivery-queue";
    }

    @GetMapping("/api/notifications/queue")
    @ResponseBody
    public DeliveryQueue inspect(@RequestParam(required = false) DeliveryQueue.Scope scope,
                                 @RequestParam(defaultValue = "0") @Min(0) @Max(1000000) int page,
                                 @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                 HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return queue.inspect(scope, page, size);
    }
}
