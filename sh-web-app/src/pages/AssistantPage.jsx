import AssistantChat from '../components/AssistantChat';

/**
 * The assistant on a page of its own: the past conversations beside the open one. It is the same chat as the panel
 * the button on the other pages opens, which this page does not show.
 */
export default function AssistantPage() {
  return (
    <section className="card card-wide assistant-page">
      <AssistantChat wide />
    </section>
  );
}
