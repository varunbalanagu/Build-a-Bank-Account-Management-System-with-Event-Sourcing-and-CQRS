package com.partnr.bank.api;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class FrontendController {

    @GetMapping("/")
    public String root() {
        return "redirect:/index.html";
    }
}
