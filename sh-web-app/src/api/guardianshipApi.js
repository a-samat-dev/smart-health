import { authRequest, withQuery } from './client';

const GUARDIANSHIPS_PATH = '/user-service/api/v1/guardianships';

/**
 * Guardians of patients under 18. Such a patient finds an adult and asks them; once the adult accepts, they book
 * the dependent's appointments and see their medical history and notifications.
 */
export const guardianshipApi = {
  /** For patients under 18: adults with this exact email, or whose name starts with the query. */
  findCandidates: (query) => authRequest(withQuery('/user-service/api/v1/guardian-candidates', { query })),

  /** Your guardians and dependents, with requests not answered yet. */
  getGuardianships: () => authRequest(GUARDIANSHIPS_PATH),

  requestGuardian: (guardianId) => authRequest(GUARDIANSHIPS_PATH, { method: 'POST', body: { guardianId } }),

  accept: (id) => authRequest(`${GUARDIANSHIPS_PATH}/${id}`, { method: 'PATCH', body: { status: 'ACCEPTED' } }),

  /** Declines or ends a guardianship, or withdraws your request. */
  remove: (id) => authRequest(`${GUARDIANSHIPS_PATH}/${id}`, { method: 'DELETE' }),
};
