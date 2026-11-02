import { authRequest, publicRequest, withQuery } from './client';
import { tokenStorage } from './tokenStorage';

const FEEDBACKS_PATH = '/feedback-service/api/v1/feedbacks';

export const feedbackApi = {
  /** A doctor's feedback, newest first. Public: it needs no access token. */
  getDoctorFeedback: (doctorId, { page = 0, size = 10 } = {}) =>
    publicRequest(withQuery(`/feedback-service/api/v1/doctors/${doctorId}/feedbacks`, { page, size })),

  /** The feedback the signed-in user wrote, newest first. */
  getMyFeedback: ({ page = 0, size = 10 } = {}) =>
    authRequest(withQuery(`/feedback-service/api/v1/users/${tokenStorage.getUserId()}/feedbacks`, { page, size })),

  createFeedback: (doctorId, text) => authRequest(FEEDBACKS_PATH, { method: 'POST', body: { doctorId, text } }),

  updateFeedback: (id, text) => authRequest(`${FEEDBACKS_PATH}/${id}`, { method: 'PUT', body: { text } }),

  deleteFeedback: (id) => authRequest(`${FEEDBACKS_PATH}/${id}`, { method: 'DELETE' }),
};
