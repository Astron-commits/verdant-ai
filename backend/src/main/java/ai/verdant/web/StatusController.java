package ai.verdant.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ai.verdant.config.VerdantProperties;
import ai.verdant.search.ExternalSourceClient;

/** Estado del servicio para que la interfaz informe al usuario (sin datos sensibles). */
@RestController
public class StatusController {

    private final List<ExternalSourceClient> sources;
    private final VerdantProperties props;

    public StatusController(List<ExternalSourceClient> sources, VerdantProperties props) {
        this.sources = sources;
        this.props = props;
    }

    @GetMapping("/api/status")
    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("analysisAvailable", true);
        m.put("analysisMode", "LOCAL");
        m.put("analysisDescription", "Análisis local de las fotos (color, luz y nitidez) + observación guiada + "
                + "base de conocimiento botánica. No se usan servicios de inteligencia artificial.");
        m.put("externalSources", sources.stream()
                .map(s -> Map.of("code", s.code(), "name", s.displayName(), "enabled", s.enabled())).toList());
        m.put("maxFileMb", props.upload().maxFileMb());
        m.put("photoRetentionMinutes", props.upload().photoRetentionMinutes());
        m.put("analysesPerDayPerIp", props.security().analysesPerDayPerIp());
        return m;
    }
}
