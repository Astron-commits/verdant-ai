package ai.verdant.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class JsonSupportTest {
    @Test
    void extraeObjetoDeBloqueMarkdownYTextoAdicional() {
        assertThat(JsonSupport.extractObject("```json\n{\"a\": {\"b\": \"}\"}}\n```")).isEqualTo("{\"a\": {\"b\": \"}\"}}");
        assertThat(JsonSupport.extractObject("Respuesta: {\"x\":1} fin")).isEqualTo("{\"x\":1}");
        assertThat(JsonSupport.extractObject("sin json")).isNull();
    }
}
