import { useState } from 'react';
import { useAuth } from '../auth/AuthContext';
import { LANGUAGES, t } from '../i18n';
import { useLanguage } from '../i18n/I18nProvider';

/**
 * English or Русский, as two buttons. The choice applies at once; for a signed-in user it is also kept on their
 * account, and if that fails the app still shows it on this device.
 */
export default function LanguageSwitch() {
  const { language } = useLanguage();
  const { changeLanguage } = useAuth();
  const [saving, setSaving] = useState(false);

  async function choose(next) {
    setSaving(true);
    try {
      await changeLanguage(next);
    } catch {
      // Shown in the new language on this device; the account keeps the old one until the next change.
    } finally {
      setSaving(false);
    }
  }

  return (
    <span className="language-switch" role="group" aria-label={t('Language')}>
      {LANGUAGES.map(({ code, name }) => (
        <button key={code} type="button" lang={code} aria-pressed={language === code} disabled={saving}
                className={language === code ? 'is-selected' : undefined} onClick={() => choose(code)}>
          {name}
        </button>
      ))}
    </span>
  );
}
