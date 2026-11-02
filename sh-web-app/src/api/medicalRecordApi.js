import { authRequest } from './client';

const recordPath = (appointmentId) => `/medical-record-service/api/v1/appointments/${appointmentId}/medical-record`;

export const medicalRecordApi = {
  /** The visit's medical record, or null while the doctor has not written anything. */
  async getMedicalRecord(appointmentId) {
    try {
      return await authRequest(recordPath(appointmentId));
    } catch (error) {
      if (error.status === 404) {
        return null;
      }
      throw error;
    }
  },

  /** For the visit's doctor: sets the recommendation, creating the record if needed. */
  saveRecommendation: (appointmentId, recommendation) =>
    authRequest(recordPath(appointmentId), { method: 'PUT', body: { recommendation } }),

  /** For the visit's doctor: attaches a PDF, JPEG or PNG, creating the record if needed. */
  addDocument(appointmentId, file) {
    const form = new FormData();
    form.append('file', file);
    return authRequest(`${recordPath(appointmentId)}/documents`, { method: 'POST', body: form });
  },

  getDocumentFile: (appointmentId, documentId) =>
    authRequest(`${recordPath(appointmentId)}/documents/${documentId}`, { responseType: 'blob' }),

  deleteDocument: (appointmentId, documentId) =>
    authRequest(`${recordPath(appointmentId)}/documents/${documentId}`, { method: 'DELETE' }),
};
