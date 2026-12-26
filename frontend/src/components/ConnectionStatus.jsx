import UpdateAge from './UpdateAge.jsx'
import '../styles/connection.css'

const LABELS = {
  live: 'Live',
  connecting: 'Connecting',
  reconnecting: 'Reconnecting',
  sample: 'Sample data',
}

// The badge in the header that says where the data comes from, with a line under it:
// how fresh the data is, and how many bad messages were ignored.
function ConnectionStatus({ status, ignoredCount, lastUpdateAt }) {
  return (
    <div className="connection">
      {/* Screen readers announce the badge when it changes, for example from Live to Reconnecting. */}
      <span className={`connection-badge is-${status}`} role="status">
        {status !== 'sample' && <span className="connection-dot" aria-hidden="true" />}
        {LABELS[status]}
      </span>
      {/* Outside the badge, so screen readers do not read the ticking time every second. */}
      <span className="connection-meta">
        <UpdateAge lastUpdateAt={lastUpdateAt} />
        {ignoredCount > 0 && (
          <span className="connection-ignored">
            {' · '}
            {ignoredCount} bad {ignoredCount === 1 ? 'message' : 'messages'} ignored
          </span>
        )}
      </span>
    </div>
  )
}

export default ConnectionStatus
