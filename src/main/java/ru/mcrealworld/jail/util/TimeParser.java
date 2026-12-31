package ru.mcrealworld.jail.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TimeParser {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("(\\d+)([smhdw]|sec|min|hour|day|week)", Pattern.CASE_INSENSITIVE);

    private TimeParser() {}

    /**
     * Парсит строку времени (30m, 2h30m, 1d, 60s) в секунды.
     * Возвращает -1 для "inf" / "forever" / "-1", и 0 при ошибке парсинга.
     */
    public static long parseToSeconds(String input) {
        if (input == null || input.isBlank()) return 0L;
        String clean = input.trim().toLowerCase();
        if (clean.equals("inf") || clean.equals("infinite") || clean.equals("forever") || clean.equals("-1") || clean.equals("навсегда")) {
            return -1L;
        }
        if (clean.matches("\\d+")) {
            return Long.parseLong(clean) * 60L; // голое число = минуты
        }

        Matcher matcher = TOKEN_PATTERN.matcher(clean);
        long total = 0L;
        boolean matched = false;
        while (matcher.find()) {
            matched = true;
            long val = Long.parseLong(matcher.group(1));
            String unit = matcher.group(2).toLowerCase();
            switch (unit) {
                case "s", "sec" -> total += val;
                case "m", "min" -> total += val * 60L;
                case "h", "hour" -> total += val * 3600L;
                case "d", "day" -> total += val * 86400L;
                case "w", "week" -> total += val * 604800L;
            }
        }
        return matched ? total : 0L;
    }

    public static String formatSeconds(long seconds) {
        if (seconds < 0) return "Бессрочно";
        if (seconds == 0) return "0 сек.";

        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;

        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append(" дн. ");
        if (hours > 0) sb.append(hours).append(" ч. ");
        if (minutes > 0) sb.append(minutes).append(" мин. ");
        if (secs > 0 && days == 0 && hours == 0) sb.append(secs).append(" сек.");
        return sb.toString().trim();
    }
}
