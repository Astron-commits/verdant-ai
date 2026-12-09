package ai.verdant.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import ai.verdant.domain.Analysis;

public interface AnalysisRepository extends JpaRepository<Analysis, String> {
}
