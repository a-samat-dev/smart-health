import { useRef, useState } from 'react';
import { t } from '../i18n';
import AssistantChat, { AssistantIcon } from './AssistantChat';

/**
 * The assistant's button at the bottom right of the page, for patients, opening the chat in a panel over the page
 * rather than going to the assistant page.
 */
export default function AssistantWidget() {
  const [open, setOpen] = useState(false);
  const launcherRef = useRef(null);

  function close() {
    setOpen(false);
    launcherRef.current?.focus();
  }

  return (
    <>
      {open && (
        <section className="assistant-panel" role="dialog" aria-label={t('Assistant')}>
          <AssistantChat onClose={close} />
        </section>
      )}
      <button ref={launcherRef} type="button" className="assistant-launcher" aria-expanded={open}
              aria-label={open ? t('Close the assistant') : t('Open the assistant')}
              title={open ? t('Close the assistant') : t('Open the assistant')}
              onClick={() => (open ? close() : setOpen(true))}>
        <AssistantIcon name={open ? 'close' : 'chat'} />
      </button>
    </>
  );
}
