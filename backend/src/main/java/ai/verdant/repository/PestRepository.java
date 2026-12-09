package ai.verdant.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ai.verdant.domain.Pest;

public interface PestRepository extends JpaRepository<Pest, Long> {

    Optional<Pest> findByScientificNameIgnoreCase(String scientificName);

    @Query("select distinct p from Pest p join p.affectedSpecies s where s.id in :speciesIds")
    List<Pest> findByAffectedSpeciesIds(@Param("speciesIds") List<Long> speciesIds);

    @Query("""
            select p from Pest p
            where lower(p.commonName) like lower(concat('%', :q, '%'))
               or lower(p.scientificName) like lower(concat('%', :q, '%'))
               or lower(p.symptoms) like lower(concat('%', :q, '%'))
            """)
    Page<Pest> search(@Param("q") String q, Pageable pageable);
}
