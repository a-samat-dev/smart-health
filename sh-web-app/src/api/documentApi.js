import { authRequest, withQuery } from './client';

const DOCUMENTS_PATH = '/medical-record-service/api/v1/documents';

export const documentApi = {
  /** The user's own documents, newest first. */
  getMyDocuments: () => authRequest(DOCUMENTS_PATH),

  /** The documents attached to a visit, newest first, for its patient, doctor and the patient's guardians. */
  getAppointmentDocuments: (appointmentId) => authRequest(withQuery(DOCUMENTS_PATH, { appointmentId })),

  getDocument: (id) => authRequest(`${DOCUMENTS_PATH}/${id}`),

  /** Uploads the files as one document's pages, in order; attached to the visit when appointmentId is given. */
  createDocument({ files, title, appointmentId }) {
    const form = new FormData();
    files.forEach((file) => form.append('files', file));
    if (title) form.append('title', title);
    if (appointmentId) form.append('appointmentId', appointmentId);
    return authRequest(DOCUMENTS_PATH, { method: 'POST', body: form });
  },

  /** A page's file; pages are numbered from 1. */
  getPageFile: (id, pageNumber) => authRequest(`${DOCUMENTS_PATH}/${id}/pages/${pageNumber}`, { responseType: 'blob' }),

  deleteDocument: (id) => authRequest(`${DOCUMENTS_PATH}/${id}`, { method: 'DELETE' }),

  /** Starts an AI analysis; the document answers with analysisStatus ANALYZING until it is done. */
  analyzeDocument: (id) => authRequest(`${DOCUMENTS_PATH}/${id}/analysis`, { method: 'POST' }),
};
