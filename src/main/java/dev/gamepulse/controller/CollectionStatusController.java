package dev.gamepulse.controller;

import dev.gamepulse.dto.CollectionView;
import dev.gamepulse.service.CollectionStatusService;
import dev.gamepulse.service.CollectionStatusService.Filter;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

@Controller
public class CollectionStatusController {
    private final CollectionStatusService status;

    public CollectionStatusController(CollectionStatusService status) {
        this.status = status;
    }

    @GetMapping("/collections")
    public String page(@RequestParam(defaultValue = "ALL") Filter state, Model model) {
        var allRows = status.list();
        model.addAttribute("allRows", allRows);
        model.addAttribute("filters", Filter.values());
        model.addAttribute("selected", state);
        model.addAttribute("rows", state.select(allRows));
        return "collections";
    }

    @GetMapping("/api/collections")
    @ResponseBody
    public List<CollectionView> collections(@RequestParam(defaultValue = "ALL") Filter state) {
        return state.select(status.list());
    }
}
