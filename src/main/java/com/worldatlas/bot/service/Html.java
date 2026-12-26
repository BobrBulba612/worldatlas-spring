package com.worldatlas.bot.service;

/** Текст от людей нельзя вставлять в HTML-сообщение как есть: из-за "<" Telegram его отклонит. */
public final class Html {
    private Html() {}

    public static String escape(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
