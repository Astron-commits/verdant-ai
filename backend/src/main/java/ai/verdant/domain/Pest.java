package ai.verdant.domain;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

import jakarta.persistence.*;

@Entity
@Table(name = "pests")
public class Pest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String commonName;

    @Column(nullable = false, unique = true)
    private String scientificName;

    @ManyToMany
    @JoinTable(name = "pest_species",
            joinColumns = @JoinColumn(name = "pest_id"),
            inverseJoinColumns = @JoinColumn(name = "species_id"))
    private Set<Species> affectedSpecies = new LinkedHashSet<>();

    @Column(columnDefinition = "TEXT")
    private String hostsNote;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String symptoms;

    @Column(columnDefinition = "TEXT")
    private String keywords;

    @Column(columnDefinition = "TEXT")
    private String control;

    @ManyToMany
    @JoinTable(name = "pest_sources",
            joinColumns = @JoinColumn(name = "pest_id"),
            inverseJoinColumns = @JoinColumn(name = "source_id"))
    private Set<Source> sources = new LinkedHashSet<>();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    @PrePersist
    void touch() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public String getCommonName() { return commonName; }
    public void setCommonName(String v) { this.commonName = v; }
    public String getScientificName() { return scientificName; }
    public void setScientificName(String v) { this.scientificName = v; }
    public Set<Species> getAffectedSpecies() { return affectedSpecies; }
    public String getHostsNote() { return hostsNote; }
    public void setHostsNote(String v) { this.hostsNote = v; }
    public String getSymptoms() { return symptoms; }
    public void setSymptoms(String v) { this.symptoms = v; }
    public String getKeywords() { return keywords; }
    public void setKeywords(String v) { this.keywords = v; }
    public String getControl() { return control; }
    public void setControl(String v) { this.control = v; }
    public Set<Source> getSources() { return sources; }
    public Instant getUpdatedAt() { return updatedAt; }
}
