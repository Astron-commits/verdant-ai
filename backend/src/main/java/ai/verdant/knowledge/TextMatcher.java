package ai.verdant.knowledge;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Normalización ligera de texto en español para comparar síntomas con la base local. */
public final class TextMatcher {

    private TextMatcher() { }

    private static final Set<String> STOP = Set.of(
            "de", "del", "la", "las", "el", "los", "un", "una", "unos", "unas", "con", "sin", "por", "para", "que",
            "en", "y", "o", "a", "al", "se", "su", "sus", "es", "son", "como", "mas", "muy", "hoja", "hojas",
            "planta", "plantas", "zona", "zonas", "parte", "partes", "puede", "pueden", "visible", "visibles",
            "presenta", "presentan", "algunas", "algunos", "otras", "otros", "sobre", "entre", "desde", "hasta",
            "cerca", "tambien", "aspecto", "posible", "posibles", "general", "imagen", "foto", "color",
            "superficie", "superior", "inferior", "nivel", "tipo", "forma", "this", "the", "and", "with");

    public static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT);
    }

    /** Raíces (stems) aproximadas de las palabras significativas del texto. */
    public static Set<String> stems(String text) {
        Set<String> out = new LinkedHashSet<>();
        for (String w : normalize(text).split("[^a-z0-9]+")) {
            if (w.length() < 3 || STOP.contains(w)) continue;
            out.add(stem(w));
        }
        return out;
    }

    static String stem(String w) {
        String s = w;
        if (s.endsWith("es") && s.length() > 5) s = s.substring(0, s.length() - 2);
        else if (s.endsWith("s") && s.length() > 4) s = s.substring(0, s.length() - 1);
        return s.length() > 6 ? s.substring(0, 6) : s;
    }
}
