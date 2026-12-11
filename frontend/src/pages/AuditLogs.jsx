import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../services/api'

export default function AuditLogs() {
  const [logs, setLogs] = useState([])
  const [error, setError] = useState('')

  useEffect(() => {
    api.get('/audit-logs')
      .then((res) => setLogs(res.data))
      .catch((err) => setError(err.response?.status === 403
        ? 'You do not have permission to view audit logs.'
        : 'Could not load logs. Try logging in again.'))
  }, [])

  return (
    <div className="p-6">
      <Link to="/" className="text-blue-700 underline">Back</Link>
      <h1 className="my-4 text-2xl font-bold">Audit Logs</h1>
      {error && <p className="text-red-600">{error}</p>}
      <div className="overflow-x-auto">
        <table className="w-full text-left">
          <thead>
            <tr><th>Time</th><th>User</th><th>Action</th><th>Document</th><th>Result</th></tr>
          </thead>
          <tbody>
            {logs.map((l) => (
              <tr key={l.id} className="border-t">
                <td className="py-2">{new Date(l.time).toLocaleString()}</td>
                <td>{l.username}</td>
                <td>{l.action}</td>
                <td>{l.document ?? '-'}</td>
                <td>{l.result}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}