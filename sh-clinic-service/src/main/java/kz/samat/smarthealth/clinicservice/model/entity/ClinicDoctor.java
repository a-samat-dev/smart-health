package kz.samat.smarthealth.clinicservice.model.entity;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** A doctor working at a clinic, with their hours there in the clinic's time zone. */
@Entity
@Table(name = "clinic_doctors")
@Getter
@Setter
@NoArgsConstructor
public class ClinicDoctor {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "clinic_id", nullable = false, updatable = false)
    private Clinic clinic;

    /** The doctor's user id. */
    @Column(nullable = false, updatable = false)
    private UUID doctorId;

    /** Copied from sh-doctor-service when the doctor joined. */
    @Column(nullable = false)
    private String doctorName;

    /** Such as "Cardiologist, Dermatologist", copied when the doctor joined. */
    @Column(nullable = false)
    private String specializations;

    @Column(nullable = false)
    private LocalTime workStart;

    @Column(nullable = false)
    private LocalTime workEnd;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "clinic_doctor_days_off", joinColumns = @JoinColumn(name = "clinic_doctor_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false)
    private Set<DayOfWeek> daysOff = new HashSet<>();

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;
}
