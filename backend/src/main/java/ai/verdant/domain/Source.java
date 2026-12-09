package ai.verdant.domain;

import java.time.LocalDate;

import jakarta.persistence.*;

/** Fuente de información registrada (base de datos, institución, organismo...). */
@Entity
@Table(name = "sources")
public class Source {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Código corto único, p. ej. GBIF, POWO, EPPO. */
    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, length = 500)
    private String url;

    /** Plantilla de búsqueda con {q}, para enlazar a la fuente original. */
    @Column(length = 500)
    private String searchUrlTemplate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private SourceType sourceType;

    @Column(length = 300)
    private String specialty;

    /** 1 (baja) a 5 (muy alta). */
    private int reliability;

    /** true si VERDANT AI tiene un conector de API pública implementado para esta fuente. */
    private boolean apiConnector;

    private LocalDate lastReviewed;

    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public String getSearchUrlTemplate() { return searchUrlTemplate; }
    public void setSearchUrlTemplate(String t) { this.searchUrlTemplate = t; }
    public SourceType getSourceType() { return sourceType; }
    public void setSourceType(SourceType sourceType) { this.sourceType = sourceType; }
    public String getSpecialty() { return specialty; }
    public void setSpecialty(String specialty) { this.specialty = specialty; }
    public int getReliability() { return reliability; }
    public void setReliability(int reliability) { this.reliability = reliability; }
    public boolean isApiConnector() { return apiConnector; }
    public void setApiConnector(boolean apiConnector) { this.apiConnector = apiConnector; }
    public LocalDate getLastReviewed() { return lastReviewed; }
    public void setLastReviewed(LocalDate lastReviewed) { this.lastReviewed = lastReviewed; }

    /** Enlace de búsqueda en la fuente original para un término. */
    public String searchLink(String term) {
        if (searchUrlTemplate == null || term == null) return url;
        return searchUrlTemplate.replace("{q}", java.net.URLEncoder.encode(term, java.nio.charset.StandardCharsets.UTF_8));
    }
}
