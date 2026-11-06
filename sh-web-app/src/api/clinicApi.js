import { authRequest, withQuery } from './client';

const CLINICS_PATH = '/clinic-service/api/v1/clinics';
const REQUESTS_PATH = '/clinic-service/api/v1/membership-requests';

export const clinicApi = {
  /**
   * Active clinics by name; name, country and city narrow them. managed lists the clinics you manage, whatever
   * their status; administrators can pass status, such as PENDING.
   */
  getClinics: ({ name, country, city, status, managed, page = 0, size = 12 } = {}) =>
    authRequest(withQuery(CLINICS_PATH, { name, country, city, status, managed, page, size })),

  getClinic: (id) => authRequest(`${CLINICS_PATH}/${id}`),

  /** You become its admin; it waits for an administrator's approval. */
  createClinic: (clinic) => authRequest(CLINICS_PATH, { method: 'POST', body: clinic }),

  updateClinic: (id, clinic) => authRequest(`${CLINICS_PATH}/${id}`, { method: 'PUT', body: clinic }),

  /** Administrators: ACTIVE or INACTIVE. */
  updateStatus: (id, status) => authRequest(`${CLINICS_PATH}/${id}/status`, { method: 'PUT', body: { status } }),

  /** The clinic's doctors with their hours there. */
  getClinicDoctors: (id) => authRequest(`${CLINICS_PATH}/${id}/doctors`),

  /** The clinics a doctor works at, with their hours at each. */
  getDoctorClinics: (doctorId) => authRequest(`/clinic-service/api/v1/doctors/${doctorId}/clinics`),

  /** The doctor or the clinic's admins: { workingHours: { start, end }, daysOff }. */
  updateWorkingHours: (clinicId, doctorId, hours) =>
    authRequest(`${CLINICS_PATH}/${clinicId}/doctors/${doctorId}`, { method: 'PUT', body: hours }),

  /** The doctor leaves, or one of the clinic's admins removes them. */
  removeDoctor: (clinicId, doctorId) =>
    authRequest(`${CLINICS_PATH}/${clinicId}/doctors/${doctorId}`, { method: 'DELETE' }),

  /** From a clinic's admin, an invitation; from the doctor, a request to join. */
  createRequest: (clinicId, doctorId, message) =>
    authRequest(REQUESTS_PATH, { method: 'POST', body: { clinicId, doctorId, message } }),

  /** A clinic's requests (clinicId) or a doctor's (doctorId), newest first. */
  getRequests: ({ clinicId, doctorId, status, page = 0, size = 50 }) =>
    authRequest(withQuery(REQUESTS_PATH, { clinicId, doctorId, status, page, size })),

  /** ACCEPTED, DECLINED or CANCELLED. */
  decideRequest: (id, status) => authRequest(`${REQUESTS_PATH}/${id}`, { method: 'PUT', body: { status } }),
};
