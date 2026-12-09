package ai.verdant.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextMatcherTest {
    @Test
    void normalizaAcentosPluralesYPalabrasVacias() {
        assertThat(TextMatcher.stems("Manchas concéntricas en las hojas"))
                .containsExactlyInAnyOrderElementsOf(TextMatcher.stems("mancha concentrica"));
        assertThat(TextMatcher.stems("la hoja de la planta")).isEmpty();
    }
}
