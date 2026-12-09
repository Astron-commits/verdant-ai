package ai.verdant.service;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import ai.verdant.analysis.ImageFeatures;
import ai.verdant.vision.VisualFindings;

/**
 * Lo que se guarda de cada análisis para regenerar los informes: rasgos de color de cada foto y lo que vieron
 * los modelos de reconocimiento (sin las fotos).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AnalysisInput(List<ImageFeatures> images, VisualFindings vision) { }
