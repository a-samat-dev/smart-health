package kz.samat.smarthealth.userservice.repository;

import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.userservice.model.entity.Guardianship;
import kz.samat.smarthealth.userservice.model.entity.GuardianshipStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GuardianshipRepository extends JpaRepository<Guardianship, UUID> {

    /** The user's guardianships on either side, oldest first, with both people loaded. */
    @EntityGraph(attributePaths = {"guardian", "dependent"})
    @Query("""
            SELECT g FROM Guardianship g
            WHERE g.guardian.id = :userId OR g.dependent.id = :userId
            ORDER BY g.createdAt, g.id
            """)
    List<Guardianship> findByUser(UUID userId);

    boolean existsByGuardianIdAndDependentId(UUID guardianId, UUID dependentId);

    boolean existsByDependentIdAndStatus(UUID dependentId, GuardianshipStatus status);

    long countByGuardianIdAndStatus(UUID guardianId, GuardianshipStatus status);

    /** Pending requests count too, so a dependent cannot ask more people than they may have as guardians. */
    long countByDependentId(UUID dependentId);
}
