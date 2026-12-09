package ai.verdant.ai;

/** Utilidades para extraer el objeto JSON de la respuesta textual de un modelo. */
public final class JsonSupport {

    private JsonSupport() { }

    /** Devuelve el primer objeto JSON equilibrado encontrado en el texto. */
    public static String extractObject(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            int end = t.lastIndexOf("```");
            if (nl > 0 && end > nl) t = t.substring(nl + 1, end).trim();
        }
        int start = t.indexOf('{');
        if (start < 0) return null;
        int depth = 0;
        boolean inString = false;
        boolean escape = false;
        for (int i = start; i < t.length(); i++) {
            char c = t.charAt(i);
            if (inString) {
                if (escape) escape = false;
                else if (c == '\\') escape = true;
                else if (c == '"') inString = false;
                continue;
            }
            if (c == '"') inString = true;
            else if (c == '{') depth++;
            else if (c == '}') {
                depth--;
                if (depth == 0) return t.substring(start, i + 1);
            }
        }
        return null;
    }
}
