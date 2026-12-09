package ai.verdant.domain;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

import jakarta.persistence.*;

/**
 * Enfermedad o condición desfavorable (hongos, bacterias, virus, deficiencias,
 * estrés ambiental, riego, daño físico). Las plagas tienen su propia tabla.
 */
@Entity
@Table(name = "diseases")
public class Disease {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ProblemType type;

    @Column(length = 300)
    private String causalAgent;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String symptoms;

    /** Palabras clave para la recuperación (separadas por coma). */
    @Column(columnDefinition = "TEXT")
    private String keywords;

    @ManyToMany
    @JoinTable(name = "disease_species",
            joinColumns = @JoinColumn(name = "disease_id"),
            inverseJoinColumns = @JoinColumn(name = "species_id"))
    private Set<Species> affectedSpecies = new LinkedHashSet<>();

    /** Hospedantes descritos en texto (p. ej. "más de 200 especies"). */
    @Column(columnDefinition = "TEXT")
    private String hostsNote;

    @Column(columnDefinition = "TEXT")
    private String favorableConditions;

    @Column(columnDefinition = "TEXT")
    private String prevention;

    @Column(columnDefinition = "TEXT")
    private String treatment;

    @ManyToMany
    @JoinTable(name = "disease_sources",
            joinColumns = @JoinColumn(name = "disease_id"),
            inverseJoinColumns = @JoinColumn(name = "source_id"))
    private Set<Source> sources = new LinkedHashSet<>();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    @PrePersist
    void touch() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String v) { this.name = v; }
    public ProblemType getType() { return type; }
    public void setType(ProblemType v) { this.type = v; }
    public String getCausalAgent() { return causalAgent; }
    public void setCausalAgent(String v) { this.causalAgent = v; }
    public String getSymptoms() { return symptoms; }
    public void setSymptoms(String v) { this.symptoms = v; }
    public String getKeywords() { return keywords; }
    public void setKeywords(String v) { this.keywords = v; }
    public Set<Species> getAffectedSpecies() { return affectedSpecies; }
    public String getHostsNote() { return hostsNote; }
    public void setHostsNote(String v) { this.hostsNote = v; }
    public String getFavorableConditions() { return favorableConditions; }
    public void setFavorableConditions(String v) { this.favorableConditions = v; }
    public String getPrevention() { return prevention; }
    public void setPrevention(String v) { this.prevention = v; }
    public String getTreatment() { return treatment; }
    public void setTreatment(String v) { this.treatment = v; }
    public Set<Source> getSources() { return sources; }
    public Instant getUpdatedAt() { return updatedAt; }
}
