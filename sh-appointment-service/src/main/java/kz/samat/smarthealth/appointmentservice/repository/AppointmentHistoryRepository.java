package kz.samat.smarthealth.appointmentservice.repository;

import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.appointmentservice.model.entity.AppointmentHistory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentHistoryRepository extends JpaRepository<AppointmentHistory, Long> {

    /** The appointment's changes, oldest first. */
    List<AppointmentHistory> findByAppointmentIdOrderByIdAsc(UUID appointmentId);
}
