import { authRequest, withQuery } from './client';

// Registration and license uploads are multipart: the profile as a JSON part, the PDF as a file part.
function doctorForm(profile, licenseFile) {
  const form = new FormData();
  if (profile) {
    form.append('doctor', new Blob([JSON.stringify(profile)], { type: 'application/json' }));
  }
  form.append('licenseFile', licenseFile);
  return form;
}

export const doctorApi = {
  getSpecializations: () => authRequest('/doctor-service/api/v1/specializations'),

  createDoctor: (profile, licenseFile) =>
    authRequest('/doctor-service/api/v1/doctors', { method: 'POST', body: doctorForm(profile, licenseFile) }),

  /**
   * Active doctors by name; name, specializationId, country and city narrow the list and combine.
   * Administrators can pass status, such as PENDING.
   */
  getDoctors: ({ name, specializationId, country, city, status, page = 0, size = 12 } = {}) =>
    authRequest(withQuery('/doctor-service/api/v1/doctors', { name, specializationId, country, city, status, page, size })),

  /** The countries, each with its cities, where doctors practise. */
  getLocations: () => authRequest('/doctor-service/api/v1/locations'),

  getDoctor: (userId) => authRequest(`/doctor-service/api/v1/doctors/${userId}`),

  updateDoctor: (userId, profile) => authRequest(`/doctor-service/api/v1/doctors/${userId}`, { method: 'PUT', body: profile }),

  /** Administrators: ACTIVE approves or reactivates, INACTIVE deactivates. */
  updateStatus: (userId, status) =>
    authRequest(`/doctor-service/api/v1/doctors/${userId}/status`, { method: 'PUT', body: { status } }),

  getLicenseFile: (userId) => authRequest(`/doctor-service/api/v1/doctors/${userId}/license-file`, { responseType: 'blob' }),

  updateLicenseFile: (userId, licenseFile) =>
    authRequest(`/doctor-service/api/v1/doctors/${userId}/license-file`, { method: 'PUT', body: doctorForm(null, licenseFile) }),
};
