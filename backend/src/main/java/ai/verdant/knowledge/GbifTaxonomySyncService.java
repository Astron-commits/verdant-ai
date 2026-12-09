package ai.verdant.knowledge;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import ai.verdant.config.VerdantProperties;
import ai.verdant.domain.Species;
import ai.verdant.repository.SpeciesRepository;
import ai.verdant.search.GbifClient;

/**
 * Actualización programada/manual: contrasta la taxonomía de las especies no
 * verificadas con GBIF. Respeta un ritmo de 1 petición por segundo y un tamaño
 * de lote limitado. Nunca sobrescribe datos: registra la clave GBIF y una nota.
 */
@Service
public class GbifTaxonomySyncService {

    private static final Logger log = LoggerFactory.getLogger(GbifTaxonomySyncService.class);

    private final SpeciesRepository speciesRepo;
    private final GbifClient gbif;
    private final VerdantProperties props;

    public GbifTaxonomySyncService(SpeciesRepository speciesRepo, GbifClient gbif, VerdantProperties props) {
        this.speciesRepo = speciesRepo;
        this.gbif = gbif;
        this.props = props;
    }

    public record SyncResult(int checked, int verified, int mismatches, List<String> messages) { }

    @Scheduled(cron = "${verdant.knowledge.sync-cron:0 0 4 * * SUN}")
    public void scheduled() {
        if (props.knowledge().scheduledSyncEnabled() && gbif.enabled()) {
            SyncResult r = syncBatch();
            log.info("Sincronización GBIF programada: {} revisadas, {} verificadas", r.checked(), r.verified());
        }
    }

    public synchronized SyncResult syncBatch() {
        List<String> messages = new ArrayList<>();
        int checked = 0, verified = 0, mismatches = 0;
        List<Species> pending = speciesRepo.findTop50ByTaxonomyVerifiedFalseOrderByIdAsc();
        for (Species s : pending.subList(0, Math.min(pending.size(), props.knowledge().syncBatchSize()))) {
            checked++;
            try {
                GbifClient.GbifMatch m = gbif.match(s.getScientificName());
                if (m == null || m.confidence() < 90) {
                    s.setVerificationNote("GBIF: sin coincidencia suficiente");
                    messages.add(s.getScientificName() + ": sin coincidencia fiable en GBIF");
                } else {
                    s.setGbifKey(m.usageKey());
                    boolean same = m.family().equalsIgnoreCase(s.getFamily()) && m.genus().equalsIgnoreCase(s.getGenus());
                    s.setTaxonomyVerified(same);
                    s.setVerificationNote(same ? "Taxonomía coincide con GBIF (" + m.status() + ")"
                            : "GBIF indica familia " + m.family() + " / género " + m.genus() + ": revisar");
                    if (same) verified++; else mismatches++;
                }
                speciesRepo.save(s);
                Thread.sleep(1000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            } catch (RuntimeException e) {
                messages.add(s.getScientificName() + ": error al consultar GBIF (" + e.getClass().getSimpleName() + ")");
            }
        }
        return new SyncResult(checked, verified, mismatches, messages);
    }
}
