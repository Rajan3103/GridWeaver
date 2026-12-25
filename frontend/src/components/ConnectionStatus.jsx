import '../styles/connection.css'

const LABELS = {
  live: 'Live',
  connecting: 'Connecting',
  reconnecting: 'Reconnecting',
  sample: 'Sample data',
}

// The small badge in the header that says where the data comes from.
// Screen readers announce it when it changes, for example from Live to Reconnecting.
function ConnectionStatus({ status, ignoredCount }) {
  return (
    <div className="connection" role="status">
      <span className={`connection-badge is-${status}`}>
        {status !== 'sample' && <span className="connection-dot" aria-hidden="true" />}
        {LABELS[status]}
      </span>
      {ignoredCount > 0 && (
        <span className="connection-ignored">
          {ignoredCount} bad {ignoredCount === 1 ? 'message' : 'messages'} ignored
        </span>
      )}
    </div>
  )
}

export default ConnectionStatus
