package ai.verdant.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ai.verdant.domain.Species;

public interface SpeciesRepository extends JpaRepository<Species, Long> {

    Optional<Species> findByScientificNameIgnoreCase(String scientificName);

    List<Species> findByGenusIgnoreCase(String genus);

    List<Species> findTop50ByTaxonomyVerifiedFalseOrderByIdAsc();

    @Query("""
            select s from Species s
            where lower(s.scientificName) like lower(concat('%', :q, '%'))
               or lower(s.commonName) like lower(concat('%', :q, '%'))
               or lower(coalesce(s.otherCommonNames, '')) like lower(concat('%', :q, '%'))
               or lower(s.family) like lower(concat('%', :q, '%'))
            """)
    Page<Species> search(@Param("q") String q, Pageable pageable);
}
