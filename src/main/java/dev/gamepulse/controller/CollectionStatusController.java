package dev.gamepulse.controller;

import dev.gamepulse.dto.CollectionView;
import dev.gamepulse.service.CollectionStatusService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

@Controller
public class CollectionStatusController {
    private final CollectionStatusService status;

    public CollectionStatusController(CollectionStatusService status) {
        this.status = status;
    }

    @GetMapping("/collections")
    public String page(Model model) {
        model.addAttribute("rows", status.list());
        return "collections";
    }

    @GetMapping("/api/collections")
    @ResponseBody
    public List<CollectionView> collections() {
        return status.list();
    }
}
