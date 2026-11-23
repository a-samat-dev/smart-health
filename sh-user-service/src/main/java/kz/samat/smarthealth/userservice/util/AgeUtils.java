package kz.samat.smarthealth.userservice.util;

import java.time.LocalDate;
import java.time.ZoneOffset;

public final class AgeUtils {

    public static final int ADULT_AGE = 18;

    private AgeUtils() {
    }

    /** Whether the user is under 18. One without a date of birth counts as an adult. */
    public static boolean isMinor(LocalDate dateOfBirth) {
        return dateOfBirth != null && dateOfBirth.plusYears(ADULT_AGE).isAfter(LocalDate.now(ZoneOffset.UTC));
    }
}
