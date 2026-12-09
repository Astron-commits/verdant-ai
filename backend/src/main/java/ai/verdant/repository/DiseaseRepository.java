package ai.verdant.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ai.verdant.domain.Disease;

public interface DiseaseRepository extends JpaRepository<Disease, Long> {

    Optional<Disease> findByNameIgnoreCase(String name);

    @Query("select distinct d from Disease d join d.affectedSpecies s where s.id in :speciesIds")
    List<Disease> findByAffectedSpeciesIds(@Param("speciesIds") List<Long> speciesIds);

    @Query("""
            select d from Disease d
            where lower(d.name) like lower(concat('%', :q, '%'))
               or lower(coalesce(d.causalAgent, '')) like lower(concat('%', :q, '%'))
               or lower(d.symptoms) like lower(concat('%', :q, '%'))
            """)
    Page<Disease> search(@Param("q") String q, Pageable pageable);
}
