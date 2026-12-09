package ai.verdant.knowledge;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Comparator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import ai.verdant.config.VerdantProperties;
import tools.jackson.databind.ObjectMapper;

/**
 * Carga la base de conocimiento inicial (classpath:knowledge/*.json) al arrancar.
 * Es idempotente: los registros existentes se omiten como duplicados.
 */
@Component
public class KnowledgeSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeSeeder.class);

    private final KnowledgeImportService importer;
    private final ObjectMapper mapper;
    private final VerdantProperties props;

    public KnowledgeSeeder(KnowledgeImportService importer, ObjectMapper mapper, VerdantProperties props) {
        this.importer = importer;
        this.mapper = mapper;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!props.knowledge().seedOnStartup()) return;
        Resource[] files = new PathMatchingResourcePatternResolver().getResources("classpath:knowledge/*.json");
        Arrays.sort(files, Comparator.comparing(Resource::getFilename));
        ImportReport total = new ImportReport();
        for (Resource f : files) {
            try (InputStream in = f.getInputStream()) {
                total.merge(importer.importBundle(mapper.readValue(in, KnowledgeBundle.class), false));
            }
        }
        log.info("Base de conocimiento: {} creados, {} ya existentes, {} completados, {} errores, {} avisos",
                total.created, total.skippedDuplicates, total.completed, total.errors.size(), total.warnings.size());
        total.errors.forEach(e -> log.warn("Error de semilla: {}", e));
        total.warnings.forEach(w -> log.warn("Aviso de semilla: {}", w));
    }
}
