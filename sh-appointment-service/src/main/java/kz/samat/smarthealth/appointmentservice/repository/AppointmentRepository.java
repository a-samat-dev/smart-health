package kz.samat.smarthealth.appointmentservice.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.appointmentservice.model.entity.Appointment;
import kz.samat.smarthealth.appointmentservice.model.entity.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID>, JpaSpecificationExecutor<Appointment> {

    /**
     * Appointments that overlap the period and have any of the users as their doctor or patient. Cancelled ones
     * are left out, as they no longer hold the time.
     */
    default List<Appointment> findOverlapping(Collection<UUID> userIds, Instant start, Instant end) {
        return findOverlappingExcept(userIds, start, end, AppointmentStatus.CANCELLED);
    }

    @Query("""
            select a from Appointment a
            where (a.doctorId in :userIds or a.clientId in :userIds)
              and a.startTime < :end and a.endTime > :start
              and a.status not in :excludedStatuses
            order by a.startTime""")
    List<Appointment> findOverlappingExcept(Collection<UUID> userIds, Instant start, Instant end,
                                            Collection<AppointmentStatus> excludedStatuses);
}
