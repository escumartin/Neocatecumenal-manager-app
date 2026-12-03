package io.github.escumartin.neocatecumenal.news.application.service;

public final class Excerpt {

    static final int MAX_CODE_POINTS = 200;

    private Excerpt() {
    }

    public static String of(String body) {
        String flat = body.replace('\n', ' ');
        if (flat.codePointCount(0, flat.length()) <= MAX_CODE_POINTS) {
            return flat;
        }
        String window = flat.substring(0, flat.offsetByCodePoints(0, MAX_CODE_POINTS));
        int lastSpace = window.lastIndexOf(' ');
        return (lastSpace > 0 ? window.substring(0, lastSpace) : window) + "…";
    }
}
