package dev.sculptedit.we;

import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.util.formatting.text.TextComponent;

import java.util.ArrayList;
import java.util.List;

/** Разбор записи вида #имя[параметры]. */
record Syntax(String name, String body) {

    static Syntax of(String input) {
        if (!input.startsWith("#")) {
            return null;
        }
        int open = input.indexOf('[');
        if (open < 0) {
            return new Syntax(input, "");
        }
        if (!input.endsWith("]")) {
            return null;
        }
        return new Syntax(input.substring(0, open), input.substring(open + 1, input.length() - 1));
    }

    /** Делит по запятым, не разрывая вложенные [..] и {..}. */
    static List<String> split(String list) {
        List<String> out = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < list.length(); i++) {
            char c = list.charAt(i);
            if (c == '[' || c == '{') {
                depth++;
            } else if (c == ']' || c == '}') {
                depth--;
            } else if (c == ',' && depth == 0) {
                out.add(list.substring(start, i));
                start = i + 1;
            }
        }
        out.add(list.substring(start));
        return out;
    }

    static double number(String text) throws InputParseException {
        try {
            double value = Double.parseDouble(text.trim());
            if (Double.isFinite(value)) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // ниже общее сообщение об ошибке
        }
        throw error("Это не число: " + text);
    }

    static InputParseException error(String message) {
        return new InputParseException(TextComponent.of(message));
    }
}
