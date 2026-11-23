// Guardianships as the signed-in user sees them: their guardians, and their dependents.

/** At most this many guardians per dependent, requests included, and dependents per guardian. */
export const MAX_GUARDIANS = 2;
export const MAX_DEPENDENTS = 10;

/** The guardianships where the user is the guardian. */
export function asGuardian(guardianships, userId) {
  return guardianships.filter((item) => item.guardian.id === userId);
}

/** The guardianships where the user is the dependent. */
export function asDependent(guardianships, userId) {
  return guardianships.filter((item) => item.dependent.id === userId);
}

/** The dependents a guardian acts for: accepted guardianships only. */
export function acceptedDependents(guardianships, userId) {
  return asGuardian(guardianships, userId).filter((item) => item.status === 'ACCEPTED').map((item) => item.dependent);
}

/** Full years since the date of birth, a yyyy-mm-dd text, on the day given. */
export function age(dateOfBirth, today = new Date()) {
  const [year, month, day] = dateOfBirth.split('-').map(Number);
  const birthdayPassed = today.getMonth() + 1 > month || (today.getMonth() + 1 === month && today.getDate() >= day);
  return today.getFullYear() - year - (birthdayPassed ? 0 : 1);
}

export const fullName = (person) => `${person.firstName} ${person.lastName}`;
