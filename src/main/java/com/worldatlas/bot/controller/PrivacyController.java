package com.worldatlas.bot.controller;

import com.worldatlas.bot.service.Terms;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Соглашение и сведения о данных обычной страницей, без входа в бота. */
@RestController
public class PrivacyController {

    @GetMapping(value = "/privacy", produces = "text/html;charset=UTF-8")
    public String privacy(@RequestParam(required = false) String lang) {
        return Terms.page("en".equals(lang));
    }
}
