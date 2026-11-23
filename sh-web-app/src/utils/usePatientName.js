import { useEffect, useState } from 'react';
import { guardianshipApi } from '../api/guardianshipApi';
import { fullName } from './guardianships';

/** The name of the dependent whose appointments or visits a guardian looks at; null while it loads. */
export function usePatientName(patientId) {
  const [name, setName] = useState(null);
  useEffect(() => {
    if (!patientId) return undefined;
    let current = true;
    guardianshipApi.getGuardianships()
      .then((loaded) => {
        const found = loaded.find((item) => item.dependent.id === patientId);
        if (current && found) setName(fullName(found.dependent));
      })
      .catch(() => {});
    return () => {
      current = false;
    };
  }, [patientId]);
  return name;
}
