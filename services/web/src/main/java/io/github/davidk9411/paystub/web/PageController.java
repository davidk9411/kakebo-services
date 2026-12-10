package io.github.davidk9411.paystub.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

/** Pages are thin HTML shells; static/js/app.js loads the data through /api. */
@Controller
public class PageController {

    @GetMapping("/")
    public String index() {
        return "index";
    }

    @GetMapping("/paystubs/{id}")
    public String detail(@PathVariable UUID id, Model model) {
        model.addAttribute("id", id);
        return "detail";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }
}
