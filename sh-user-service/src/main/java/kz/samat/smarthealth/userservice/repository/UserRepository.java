package kz.samat.smarthealth.userservice.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import kz.samat.smarthealth.userservice.model.entity.User;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** The dependent's accepted guardians. */
    @Query("""
            SELECT u FROM Guardianship g JOIN g.guardian u
            WHERE g.dependent.id = :dependentId AND g.status = kz.samat.smarthealth.userservice.model.entity.GuardianshipStatus.ACCEPTED
            ORDER BY g.createdAt
            """)
    List<User> findGuardians(UUID dependentId);

    /**
     * Other users with this exact email, or whose first name, last name or full name starts with the name, which
     * must be in lower case.
     */
    @Query("""
            SELECT u FROM User u
            WHERE u.id <> :excludedId
              AND (u.email = :email
                   OR LOWER(u.firstName) LIKE CONCAT(:name, '%')
                   OR LOWER(u.lastName) LIKE CONCAT(:name, '%')
                   OR LOWER(CONCAT(u.firstName, ' ', u.lastName)) LIKE CONCAT(:name, '%'))
            ORDER BY u.lastName, u.firstName, u.id
            """)
    List<User> searchByEmailOrName(String email, String name, UUID excludedId, Limit limit);
}
