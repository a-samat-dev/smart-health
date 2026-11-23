import { t } from '../i18n/index.js';
// How an appointment reads to the signed-in user, who may be its patient, its patient's guardian or its doctor.

/** The other person in the appointment: the patient for its doctor, the doctor for everyone else. */
export function otherParty(appointment, userId) {
  return appointment.doctorId === userId ? appointment.clientName : t('Dr. {name}', { name: appointment.doctorName });
}

/** "as-doctor" for appointments booked with the user, "as-patient" for those they or their guardian booked. */
export function roleClass(appointment, userId) {
  return appointment.doctorId === userId ? 'as-doctor' : 'as-patient';
}
