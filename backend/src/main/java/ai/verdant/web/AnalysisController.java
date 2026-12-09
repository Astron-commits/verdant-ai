package ai.verdant.web;

import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ai.verdant.service.AnalysisCoordinator;
import ai.verdant.service.model.AnalysisResult;
import ai.verdant.service.model.CompleteReport;
import ai.verdant.service.model.QuickReport;

@RestController
@RequestMapping("/api/analyses")
public class AnalysisController {

    private final AnalysisCoordinator coordinator;

    public AnalysisController(AnalysisCoordinator coordinator) {
        this.coordinator = coordinator;
    }

    /**
     * PLANTEAR: recibe de 1 a 3 imágenes (campo "images"), opcionalmente su posición
     * ("slots": 1..3) y la observación guiada en JSON (campo "observation").
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AnalysisResult analyze(@RequestParam("images") List<MultipartFile> images,
                                  @RequestParam(value = "slots", required = false) List<Integer> slots,
                                  @RequestParam(value = "observation", required = false) String observation) {
        return coordinator.analyze(images, slots, observation);
    }

    @GetMapping("/{id}")
    public AnalysisResult get(@PathVariable String id) {
        return coordinator.get(id);
    }

    @PostMapping("/{id}/quick-report")
    public QuickReport quick(@PathVariable String id) {
        return coordinator.quick(id);
    }

    @PostMapping("/{id}/complete-report")
    public CompleteReport complete(@PathVariable String id) {
        return coordinator.complete(id);
    }

    @GetMapping("/{id}/report.pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable String id,
                                      @RequestParam(value = "download", defaultValue = "false") boolean download) {
        byte[] pdf = coordinator.pdf(id);
        String filename = "verdant-ai-informe-" + id.substring(0, 8) + ".pdf";
        ContentDisposition cd = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(filename).build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(pdf);
    }
}
