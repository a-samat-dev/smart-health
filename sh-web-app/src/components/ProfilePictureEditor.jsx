import { useState } from 'react';
import { userApi } from '../api/userApi';
import { forgetProfilePicture } from '../utils/profilePictures';
import Avatar from './Avatar';
import ErrorMessage from './ErrorMessage';
import { t } from '../i18n';

const TYPES = ['image/jpeg', 'image/png', 'image/webp'];
const MAX_BYTES = 5 * 1024 * 1024;

/** Your picture, with buttons to upload a new one or remove it. Calls onChange with your updated profile. */
export default function ProfilePictureEditor({ profile, onChange }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  // Changes after every upload or removal, so the avatar loads the picture again.
  const [version, setVersion] = useState(0);

  async function change(action) {
    setBusy(true);
    setError(null);
    try {
      const updated = await action();
      forgetProfilePicture(profile.id);
      setVersion((value) => value + 1);
      onChange(updated);
    } catch (changeError) {
      setError(changeError);
    } finally {
      setBusy(false);
    }
  }

  function upload(event) {
    const file = event.target.files[0];
    // Lets the same file be chosen again after an error.
    event.target.value = '';
    if (!file) {
      return;
    }
    // The service checks too; these give a clear message before a long upload.
    if (!TYPES.includes(file.type)) {
      setError({ message: t('Choose a JPEG, PNG or WebP image.') });
      return;
    }
    if (file.size > MAX_BYTES) {
      setError({ message: t('The picture must be at most 5 MB.') });
      return;
    }
    change(() => userApi.updateProfilePicture(file));
  }

  return (
    <div className="picture-editor">
      <Avatar key={version} userId={profile.id} firstName={profile.firstName} lastName={profile.lastName} large />
      <div className="picture-editor-controls">
        <div className="actions">
          <label className={`button button-secondary${busy ? ' button-busy' : ''}`}>
            {busy ? t('Saving…') : profile.hasProfilePicture ? t('Change picture') : t('Upload picture')}
            <input type="file" accept={TYPES.join(',')} className="visually-hidden" disabled={busy} onChange={upload} />
          </label>
          {profile.hasProfilePicture && (
            <button type="button" className="button button-secondary" disabled={busy}
                    onClick={() => change(async () => {
                      await userApi.deleteProfilePicture();
                      return { ...profile, hasProfilePicture: false };
                    })}>
              {t('Remove')}
            </button>
          )}
        </div>
        <p className="hint-flush">{t('JPEG, PNG or WebP, up to 5 MB. Everyone signed in can see it.')}</p>
        <ErrorMessage error={error} />
      </div>
    </div>
  );
}
