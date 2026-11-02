import { userApi } from '../api/userApi';

// Object URLs of the pictures loaded so far, or null for users without one, so a list of doctors does not
// fetch the same picture again on every visit.
const pictures = new Map();

/** Resolves to an object URL of the user's picture, or null when they have none or it cannot be loaded. */
export function loadProfilePicture(userId) {
  if (!pictures.has(userId)) {
    const picture = userApi.getProfilePicture(userId)
      .then((file) => URL.createObjectURL(file))
      .catch((error) => {
        // Only "no picture" is remembered; anything else is tried again next time.
        if (error.status !== 404) {
          pictures.delete(userId);
        }
        return null;
      });
    pictures.set(userId, picture);
  }
  return pictures.get(userId);
}

/** Drops the remembered picture after it changed, so the next load fetches the new one. */
export function forgetProfilePicture(userId) {
  const picture = pictures.get(userId);
  pictures.delete(userId);
  picture?.then((url) => url && URL.revokeObjectURL(url));
}
