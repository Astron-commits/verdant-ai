package ai.verdant.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import ai.verdant.domain.Source;

public interface SourceRepository extends JpaRepository<Source, Long> {
    Optional<Source> findByCodeIgnoreCase(String code);
}
