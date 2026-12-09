package ai.verdant.domain;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

import jakarta.persistence.*;

@Entity
@Table(name = "species", indexes = {
        @Index(name = "idx_species_genus", columnList = "genus"),
        @Index(name = "idx_species_family", columnList = "family")})
public class Species {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String scientificName;

    @Column(nullable = false)
    private String commonName;

    /** Otros nombres comunes separados por coma. */
    @Column(length = 500)
    private String otherCommonNames;

    @Column(nullable = false, length = 120)
    private String family;

    @Column(nullable = false, length = 120)
    private String genus;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(columnDefinition = "TEXT")
    private String morphology;

    @Column(columnDefinition = "TEXT")
    private String leaves;

    @Column(columnDefinition = "TEXT")
    private String flowersFruits;

    @Column(columnDefinition = "TEXT")
    private String distribution;

    @Column(columnDefinition = "TEXT")
    private String growingConditions;

    /** Clave del taxón en GBIF, rellenada por la sincronización. */
    private Long gbifKey;

    /** true cuando la taxonomía fue contrastada automáticamente con GBIF. */
    private boolean taxonomyVerified;

    @Column(length = 500)
    private String verificationNote;

    @ManyToMany
    @JoinTable(name = "species_sources",
            joinColumns = @JoinColumn(name = "species_id"),
            inverseJoinColumns = @JoinColumn(name = "source_id"))
    private Set<Source> sources = new LinkedHashSet<>();

    /**
     * Rasgos morfológicos observables para la clave de identificación guiada, en JSON:
     * {"habit":["hierba"],"leafType":["compuesta"],...}. Ver catalog/observation-catalog.json.
     */
    @Column(columnDefinition = "TEXT")
    private String traits;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    @PrePersist
    void touch() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public String getScientificName() { return scientificName; }
    public void setScientificName(String v) { this.scientificName = v; }
    public String getCommonName() { return commonName; }
    public void setCommonName(String v) { this.commonName = v; }
    public String getOtherCommonNames() { return otherCommonNames; }
    public void setOtherCommonNames(String v) { this.otherCommonNames = v; }
    public String getFamily() { return family; }
    public void setFamily(String v) { this.family = v; }
    public String getGenus() { return genus; }
    public void setGenus(String v) { this.genus = v; }
    public String getDescription() { return description; }
    public void setDescription(String v) { this.description = v; }
    public String getMorphology() { return morphology; }
    public void setMorphology(String v) { this.morphology = v; }
    public String getLeaves() { return leaves; }
    public void setLeaves(String v) { this.leaves = v; }
    public String getFlowersFruits() { return flowersFruits; }
    public void setFlowersFruits(String v) { this.flowersFruits = v; }
    public String getDistribution() { return distribution; }
    public void setDistribution(String v) { this.distribution = v; }
    public String getGrowingConditions() { return growingConditions; }
    public void setGrowingConditions(String v) { this.growingConditions = v; }
    public Long getGbifKey() { return gbifKey; }
    public void setGbifKey(Long v) { this.gbifKey = v; }
    public boolean isTaxonomyVerified() { return taxonomyVerified; }
    public void setTaxonomyVerified(boolean v) { this.taxonomyVerified = v; }
    public String getVerificationNote() { return verificationNote; }
    public void setVerificationNote(String v) { this.verificationNote = v; }
    public String getTraits() { return traits; }
    public void setTraits(String v) { this.traits = v; }
    public Set<Source> getSources() { return sources; }
    public Instant getUpdatedAt() { return updatedAt; }
}
