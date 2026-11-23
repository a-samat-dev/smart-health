import { authRequest } from './client';
import { tokenStorage } from './tokenStorage';

// The signed-in user's own account; its id comes with the session.
const ownUserPath = () => `/user-service/api/v1/users/${tokenStorage.getUserId()}`;

const picturePath = (userId) => `/user-service/api/v1/users/${userId}/profile-picture`;

export const userApi = {
  getProfile: () => authRequest(ownUserPath()),

  updateProfile: (profile) => authRequest(ownUserPath(), { method: 'PUT', body: profile }),

  /** language is EN or RU; returns your updated profile. */
  updateLanguage: (language) => authRequest(`${ownUserPath()}/language`, { method: 'PUT', body: { language } }),

  /** Any user's picture, as a Blob; fails with status 404 when they have none. */
  getProfilePicture: (userId) => authRequest(picturePath(userId), { responseType: 'blob' }),

  /** Sets your picture and returns your updated profile. */
  updateProfilePicture: (file) => {
    const form = new FormData();
    form.append('file', file);
    return authRequest(picturePath(tokenStorage.getUserId()), { method: 'PUT', body: form });
  },

  deleteProfilePicture: () => authRequest(picturePath(tokenStorage.getUserId()), { method: 'DELETE' }),
};
