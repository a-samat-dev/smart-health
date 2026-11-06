import { authRequest, publicRequest, withQuery } from './client';
import { tokenStorage } from './tokenStorage';

const FEEDBACKS_PATH = '/feedback-service/api/v1/feedbacks';

export const feedbackApi = {
  /** A doctor's feedback, newest first. Public: it needs no access token. */
  getDoctorFeedback: (doctorId, { page = 0, size = 10 } = {}) =>
    publicRequest(withQuery(`/feedback-service/api/v1/doctors/${doctorId}/feedbacks`, { page, size })),

  /** A clinic's feedback, newest first. Public, like a doctor's. */
  getClinicFeedback: (clinicId, { page = 0, size = 10 } = {}) =>
    publicRequest(withQuery(`/feedback-service/api/v1/clinics/${clinicId}/feedbacks`, { page, size })),

  /** { average, count }: the average of 0 to 5 stars, null while nobody has rated. */
  getDoctorRating: (doctorId) => publicRequest(`/feedback-service/api/v1/doctors/${doctorId}/rating`),

  getClinicRating: (clinicId) => publicRequest(`/feedback-service/api/v1/clinics/${clinicId}/rating`),

  /** The feedback the signed-in user wrote, newest first. */
  getMyFeedback: ({ page = 0, size = 10 } = {}) =>
    authRequest(withQuery(`/feedback-service/api/v1/users/${tokenStorage.getUserId()}/feedbacks`, { page, size })),

  /** about is { doctorId } or { clinicId }; rating is 0 to 5 stars and the text is optional. */
  createFeedback: (about, rating, text) =>
    authRequest(FEEDBACKS_PATH, { method: 'POST', body: { ...about, rating, text: text.trim() || null } }),

  updateFeedback: (id, rating, text) =>
    authRequest(`${FEEDBACKS_PATH}/${id}`, { method: 'PUT', body: { rating, text: text.trim() || null } }),

  deleteFeedback: (id) => authRequest(`${FEEDBACKS_PATH}/${id}`, { method: 'DELETE' }),
};
