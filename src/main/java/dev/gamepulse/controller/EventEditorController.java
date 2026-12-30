package dev.gamepulse.controller;

import dev.gamepulse.domain.GameEvent;
import dev.gamepulse.dto.EventForm;
import dev.gamepulse.service.EventEditor;
import dev.gamepulse.service.FeedService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.YearMonth;

@Controller
@RequestMapping("/events")
public class EventEditorController {
    private final EventEditor editor;
    private final FeedService feed;

    public EventEditorController(EventEditor editor, FeedService feed) {
        this.editor = editor;
        this.feed = feed;
    }

    @GetMapping("/new")
    public String create(@RequestParam(required = false) @Positive Long gameId, Model model) {
        model.addAttribute("form", EventForm.empty());
        return show(model, gameId, null);
    }

    @GetMapping("/{gameId}/{key}/edit")
    public String edit(@PathVariable @Positive long gameId, @PathVariable String key, Model model) {
        var event = editor.get(gameId, key);
        model.addAttribute("form", EventForm.from(event));
        return show(model, gameId, event);
    }

    @PostMapping("/new")
    public String add(@RequestParam @Positive long gameId, @Valid @ModelAttribute("form") EventForm form,
                      BindingResult errors, Model model, HttpServletResponse response, RedirectAttributes redirect) {
        return save(gameId, null, 0, form, errors, model, response, redirect);
    }

    @PostMapping("/{gameId}/{key}/edit")
    public String update(@PathVariable @Positive long gameId, @PathVariable String key, @RequestParam @Min(0) long revision,
                         @Valid @ModelAttribute("form") EventForm form, BindingResult errors,
                         Model model, HttpServletResponse response, RedirectAttributes redirect) {
        return save(gameId, key, revision, form, errors, model, response, redirect);
    }

    private String save(long gameId, String key, long revision, EventForm form, BindingResult errors,
                        Model model, HttpServletResponse response, RedirectAttributes redirect) {
        try {
            if (errors.hasErrors()) throw new EventEditor.Invalid("제목, 공지 주소와 날짜, 서버 시간대, 시작 날짜를 확인하세요.");
            var event = editor.save(gameId, key, revision, form);
            return calendar(event, redirect, key == null ? "일정을 등록했습니다." : "일정을 수정했습니다.");
        } catch (EventEditor.Invalid ex) {
            response.setStatus(400);
            model.addAttribute("problem", ex.getMessage());
            var event = key == null ? null : editor.get(gameId, key);
            if (event != null && event.revision() != revision) throw new EventEditor.Conflict();
            return show(model, gameId, event);
        }
    }

    @PostMapping("/{gameId}/{key}/{action:cancel|restore}")
    public String change(@PathVariable @Positive long gameId, @PathVariable String key, @PathVariable String action,
                         @RequestParam @Min(0) long revision, RedirectAttributes redirect) {
        boolean cancel = action.equals("cancel");
        var event = editor.changeCancellation(gameId, key, revision, cancel);
        return calendar(event, redirect, cancel ? "일정을 취소했습니다." : "일정을 복구했습니다.");
    }

    private String show(Model model, Long gameId, GameEvent event) {
        model.addAttribute("event", event);
        model.addAttribute("selected", gameId == null ? null : feed.game(gameId));
        model.addAttribute("games", feed.games());
        return "event-form";
    }

    private String calendar(GameEvent event, RedirectAttributes redirect, String message) {
        redirect.addAttribute("month", YearMonth.from(event.firstDay()).toString());
        redirect.addAttribute("gameId", event.gameId());
        redirect.addFlashAttribute("notice", message);
        return "redirect:/events";
    }
}
