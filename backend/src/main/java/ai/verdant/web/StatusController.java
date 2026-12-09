package ai.verdant.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import ai.verdant.ai.ReasoningEngine;
import ai.verdant.ai.VisionAnalyzer;
import ai.verdant.ai.model.ReasoningRequest;
import ai.verdant.config.VerdantProperties;
import ai.verdant.search.ExternalSourceClient;

/** Estado de configuración (sin revelar claves) para que la interfaz informe al usuario. */
@RestController
public class StatusController {

    private final VisionAnalyzer vision;
    private final ReasoningEngine reasoning;
    private final List<ExternalSourceClient> sources;
    private final VerdantProperties props;

    public StatusController(VisionAnalyzer vision, ReasoningEngine reasoning, List<ExternalSourceClient> sources,
                            VerdantProperties props) {
        this.vision = vision;
        this.reasoning = reasoning;
        this.sources = sources;
        this.props = props;
    }

    @GetMapping("/api/status")
    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("demoMode", props.ai().demoMode());
        m.put("vision", Map.of("provider", vision.name(), "model", vision.model(), "configured", vision.isConfigured()));
        m.put("reasoning", Map.of("provider", reasoning.name(),
                "quickModel", reasoning.model(ReasoningRequest.Depth.QUICK),
                "completeModel", reasoning.model(ReasoningRequest.Depth.COMPLETE),
                "configured", reasoning.isConfigured()));
        m.put("externalSources", sources.stream()
                .map(s -> Map.of("code", s.code(), "name", s.displayName(), "enabled", s.enabled())).toList());
        m.put("maxFileMb", props.upload().maxFileMb());
        m.put("photoRetentionMinutes", props.upload().photoRetentionMinutes());
        m.put("analysisAvailable", props.ai().demoMode() || vision.isConfigured());
        return m;
    }
}
