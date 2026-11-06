package kz.samat.smarthealth.doctorservice.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import kz.samat.smarthealth.doctorservice.model.dto.DoctorFilter;
import kz.samat.smarthealth.doctorservice.model.entity.Doctor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

/** Turns a {@link DoctorFilter} into a query condition; blank fields do not narrow the list. */
public final class DoctorSpecifications {

    private static final char ESCAPE = '\\';

    private DoctorSpecifications() {
    }

    public static Specification<Doctor> matching(DoctorFilter filter) {
        return (root, query, builder) -> {
            List<Predicate> conditions = new ArrayList<>();

            // Every word must appear in the first or the last name, so "aig nurl" finds Aigerim Nurlanova.
            if (StringUtils.hasText(filter.getName())) {
                Expression<String> firstName = builder.lower(root.get("firstName"));
                Expression<String> lastName = builder.lower(root.get("lastName"));
                for (String word : filter.getName().trim().toLowerCase(Locale.ROOT).split("\\s+")) {
                    String pattern = contains(word);
                    conditions.add(builder.or(builder.like(firstName, pattern, ESCAPE), builder.like(lastName, pattern, ESCAPE)));
                }
            }
            if (filter.getSpecializationId() != null) {
                conditions.add(builder.equal(root.join("specializations").get("id"), filter.getSpecializationId()));
                // The join gives one row per specialization; a doctor must appear once.
                query.distinct(true);
            }
            if (StringUtils.hasText(filter.getCountry())) {
                conditions.add(builder.equal(builder.lower(root.get("address").get("country")),
                        filter.getCountry().trim().toLowerCase(Locale.ROOT)));
            }
            if (filter.getStatus() != null) {
                conditions.add(builder.equal(root.get("status"), filter.getStatus()));
            }
            if (StringUtils.hasText(filter.getCity())) {
                conditions.add(builder.like(builder.lower(root.get("address").get("city")),
                        contains(filter.getCity().trim().toLowerCase(Locale.ROOT)), ESCAPE));
            }
            return builder.and(conditions.toArray(Predicate[]::new));
        };
    }

    /** A LIKE pattern for text anywhere in a value; % and _ in the text match only themselves. */
    private static String contains(String text) {
        String escaped = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
