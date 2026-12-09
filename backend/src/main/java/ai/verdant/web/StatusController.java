package ai.verdant.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ai.verdant.config.VerdantProperties;
import ai.verdant.vision.VisionAnalyzer;
import ai.verdant.search.ExternalSourceClient;

/** Estado del servicio para que la interfaz informe al usuario (sin datos sensibles). */
@RestController
public class StatusController {

    private final List<ExternalSourceClient> sources;
    private final VerdantProperties props;
    private final VisionAnalyzer vision;

    public StatusController(List<ExternalSourceClient> sources, VerdantProperties props, VisionAnalyzer vision) {
        this.sources = sources;
        this.vision = vision;
        this.props = props;
    }

    @GetMapping("/api/status")
    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<String> models = vision.models();
        m.put("analysisAvailable", !models.isEmpty());
        m.put("analysisMode", "AUTOMATICO_SERVIDOR");
        m.put("analysisDescription", "Análisis automático de las fotos con modelos abiertos de reconocimiento de plantas "
                + "(Pl@ntNet, MobileCLIP y un modelo de hojas PlantVillage) ejecutados en este servidor, contrastado con la "
                + "base de conocimiento botánica. Sin Gemini ni DeepSeek.");
        m.put("visionModels", models);
        m.put("externalSources", sources.stream()
                .map(s -> Map.of("code", s.code(), "name", s.displayName(), "enabled", s.enabled())).toList());
        m.put("maxFileMb", props.upload().maxFileMb());
        m.put("photoRetentionMinutes", props.upload().photoRetentionMinutes());
        m.put("analysesPerDayPerIp", props.security().analysesPerDayPerIp());
        return m;
    }
}
