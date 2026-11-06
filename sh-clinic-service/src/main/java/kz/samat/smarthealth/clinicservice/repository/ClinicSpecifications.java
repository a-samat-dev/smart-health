package kz.samat.smarthealth.clinicservice.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;
import kz.samat.smarthealth.clinicservice.model.dto.ClinicFilter;
import kz.samat.smarthealth.clinicservice.model.entity.Clinic;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

/** Turns a {@link ClinicFilter} into a query condition; blank fields do not narrow the list. */
public final class ClinicSpecifications {

    private static final char ESCAPE = '\\';

    private ClinicSpecifications() {
    }

    /** The filter's clinics; with managed set, only those adminId manages. */
    public static Specification<Clinic> matching(ClinicFilter filter, UUID adminId) {
        return (root, query, builder) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (StringUtils.hasText(filter.getName())) {
                conditions.add(builder.like(builder.lower(root.get("name")), contains(filter.getName()), ESCAPE));
            }
            if (StringUtils.hasText(filter.getCountry())) {
                conditions.add(builder.equal(builder.lower(root.get("country")), filter.getCountry().trim().toLowerCase(Locale.ROOT)));
            }
            if (StringUtils.hasText(filter.getCity())) {
                conditions.add(builder.like(builder.lower(root.get("city")), contains(filter.getCity()), ESCAPE));
            }
            if (filter.getStatus() != null) {
                conditions.add(builder.equal(root.get("status"), filter.getStatus()));
            }
            if (filter.isManaged()) {
                conditions.add(builder.isMember(adminId, root.get("adminIds")));
            }
            return builder.and(conditions.toArray(Predicate[]::new));
        };
    }

    /** A LIKE pattern for text anywhere in a value; % and _ in the text match only themselves. */
    private static String contains(String text) {
        String escaped = text.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
