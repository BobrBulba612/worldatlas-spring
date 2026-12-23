package com.worldatlas.bot.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/** Basic-авторизация для /admin. Логин: admin, пароль: переменная ADMIN_PASSWORD. */
public class AdminPasswordInterceptor implements HandlerInterceptor {
    private final String password;

    public AdminPasswordInterceptor(String password) {
        this.password = password;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (password == null || password.isBlank()) {
            response.setStatus(404); // пароль не задан — страница выключена
            return false;
        }
        String expected = "Basic " + Base64.getEncoder()
            .encodeToString(("admin:" + password).getBytes(StandardCharsets.UTF_8));
        String actual = request.getHeader("Authorization");
        if (actual != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                                                    actual.getBytes(StandardCharsets.UTF_8))) {
            return true;
        }
        response.setStatus(401);
        response.setHeader("WWW-Authenticate", "Basic realm=\"admin\"");
        return false;
    }
}
