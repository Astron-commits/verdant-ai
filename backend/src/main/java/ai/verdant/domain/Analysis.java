package ai.verdant.domain;

import java.time.Instant;

import jakarta.persistence.*;

/**
 * Registro de un análisis. No guarda fotografías ni datos personales: solo el
 * resultado estructurado y una huella (hash) del conjunto de imágenes para la caché.
 */
@Entity
@Table(name = "analyses", indexes = @Index(name = "idx_analysis_hash", columnList = "imageHash"))
public class Analysis {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private String proposedIdentification;

    private String proposedCommonName;

    @Column(columnDefinition = "TEXT")
    private String symptomsObserved;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private HealthStatus healthStatus;

    private double confidence;

    @Column(length = 64)
    private String imageHash;

    /** Observación visual estructurada (sin imágenes) en JSON. */
    @Column(columnDefinition = "TEXT")
    private String visionJson;

    /** Resultado inicial (PLANTEAR) en JSON. */
    @Column(columnDefinition = "TEXT")
    private String resultJson;

    /** Informe rápido en JSON (si se generó). */
    @Column(columnDefinition = "TEXT")
    private String quickReportJson;

    /** Informe completo en JSON (si se generó). */
    @Column(columnDefinition = "TEXT")
    private String completeReportJson;

    /** Fuentes utilizadas (lista separada por saltos de línea: nombre | url). */
    @Column(columnDefinition = "TEXT")
    private String sourcesUsed;

    private boolean demo;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Instant getCreatedAt() { return createdAt; }
    public String getProposedIdentification() { return proposedIdentification; }
    public void setProposedIdentification(String v) { this.proposedIdentification = v; }
    public String getProposedCommonName() { return proposedCommonName; }
    public void setProposedCommonName(String v) { this.proposedCommonName = v; }
    public String getSymptomsObserved() { return symptomsObserved; }
    public void setSymptomsObserved(String v) { this.symptomsObserved = v; }
    public HealthStatus getHealthStatus() { return healthStatus; }
    public void setHealthStatus(HealthStatus v) { this.healthStatus = v; }
    public double getConfidence() { return confidence; }
    public void setConfidence(double v) { this.confidence = v; }
    public String getImageHash() { return imageHash; }
    public void setImageHash(String v) { this.imageHash = v; }
    public String getVisionJson() { return visionJson; }
    public void setVisionJson(String v) { this.visionJson = v; }
    public String getResultJson() { return resultJson; }
    public void setResultJson(String v) { this.resultJson = v; }
    public String getQuickReportJson() { return quickReportJson; }
    public void setQuickReportJson(String v) { this.quickReportJson = v; }
    public String getCompleteReportJson() { return completeReportJson; }
    public void setCompleteReportJson(String v) { this.completeReportJson = v; }
    public String getSourcesUsed() { return sourcesUsed; }
    public void setSourcesUsed(String v) { this.sourcesUsed = v; }
    public boolean isDemo() { return demo; }
    public void setDemo(boolean demo) { this.demo = demo; }
}
