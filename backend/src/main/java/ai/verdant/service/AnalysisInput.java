package ai.verdant.service;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import ai.verdant.analysis.ImageFeatures;
import ai.verdant.analysis.Observation;

/** Lo que se guarda de cada análisis para regenerar los informes: observación y rasgos de imagen (sin fotos). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AnalysisInput(Observation observation, List<ImageFeatures> images) { }
