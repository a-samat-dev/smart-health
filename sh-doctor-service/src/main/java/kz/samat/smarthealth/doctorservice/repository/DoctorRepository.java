package kz.samat.smarthealth.doctorservice.repository;

import java.util.List;
import java.util.UUID;

import kz.samat.smarthealth.doctorservice.model.entity.Doctor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface DoctorRepository extends JpaRepository<Doctor, UUID>, JpaSpecificationExecutor<Doctor> {

    /** Each country and city that has an active doctor, once, sorted by country and then city. */
    @Query("select distinct d.address.country, d.address.city from Doctor d "
            + "where d.status = kz.samat.smarthealth.doctorservice.model.entity.DoctorStatus.ACTIVE "
            + "order by d.address.country, d.address.city")
    List<Object[]> findCountriesAndCities();

    boolean existsByLicenseNumberAndUserIdNot(String licenseNumber, UUID userId);
}
