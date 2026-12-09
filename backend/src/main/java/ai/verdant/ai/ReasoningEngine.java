package ai.verdant.ai;

import ai.verdant.ai.model.ReasoningRequest;
import ai.verdant.ai.model.ReasoningResult;

/** Proveedor de investigación y razonamiento. Implementación actual: DeepSeek. */
public interface ReasoningEngine {
    String name();
    String model(ReasoningRequest.Depth depth);
    boolean isConfigured();
    ReasoningResult reason(ReasoningRequest request);
}
