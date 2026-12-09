package ai.verdant.web;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ai.verdant.knowledge.GbifTaxonomySyncService;
import ai.verdant.knowledge.ImportReport;
import ai.verdant.knowledge.KnowledgeBundle;
import ai.verdant.knowledge.KnowledgeImportService;

/** Actualización manual de la base de conocimiento. Protegido por X-Admin-Token. */
@RestController
@RequestMapping("/api/admin/knowledge")
public class AdminController {

    private final KnowledgeImportService importer;
    private final GbifTaxonomySyncService sync;

    public AdminController(KnowledgeImportService importer, GbifTaxonomySyncService sync) {
        this.importer = importer;
        this.sync = sync;
    }

    @PostMapping("/import")
    public ImportReport importBundle(@RequestBody KnowledgeBundle bundle,
                                     @RequestParam(defaultValue = "false") boolean overwrite) {
        return importer.importBundle(bundle, overwrite);
    }

    @PostMapping("/sync-gbif")
    public GbifTaxonomySyncService.SyncResult syncGbif() {
        return sync.syncBatch();
    }
}
