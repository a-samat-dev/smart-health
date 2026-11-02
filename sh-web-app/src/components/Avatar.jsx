import { useEffect, useState } from 'react';
import { loadProfilePicture } from '../utils/profilePictures';

/**
 * A user's round profile picture, or their initials while it loads and when they have none. Decorative:
 * the user's name is always written next to it.
 */
export default function Avatar({ userId, firstName, lastName, large = false }) {
  const [url, setUrl] = useState(null);

  useEffect(() => {
    let current = true;
    setUrl(null);
    loadProfilePicture(userId).then((loaded) => current && setUrl(loaded));
    return () => {
      current = false;
    };
  }, [userId]);

  const className = large ? 'avatar avatar-large' : 'avatar';
  return url
    ? <img src={url} alt="" className={`${className} avatar-image`} />
    : <span className={className} aria-hidden="true">{firstName.charAt(0)}{lastName.charAt(0)}</span>;
}
