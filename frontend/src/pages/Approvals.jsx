import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../services/api'

export default function Approvals() {
  const [docs, setDocs] = useState([])
  const [error, setError] = useState('')

  const load = () => api.get('/approvals/pending')
    .then((res) => setDocs(res.data))
    .catch(() => setError('You do not have permission to review documents.'))

  useEffect(() => { load() }, [])

  async function decide(doc, decision) {
    const comment = prompt(decision === 'REJECTED'
      ? 'Reason for rejection (required)' : 'Comment (optional)')
    if (comment === null) return
    try {
      await api.post(`/approvals/${doc.id}/decision`, null,
        { params: { decision, comment: comment || undefined } })
      alert(decision === 'APPROVED' ? 'Approved' : 'Rejected')
      load()
    } catch (err) {
      alert(err.response?.status === 403
        ? 'You cannot review your own document'
        : 'Could not save the decision')
    }
  }

  async function history(doc) {
    try {
      const { data } = await api.get(`/documents/${doc.id}/approval-history`)
      alert(data.map((h) => `${new Date(h.time).toLocaleString()} - ${h.actor}: ${h.event}`
        + (h.comment ? ` (${h.comment})` : '')).join('\n') || 'No history')
    } catch {
      alert('Could not load history')
    }
  }

  const action = 'ml-3 text-blue-700 underline'

  return (
    <div className="p-6">
      <Link to="/" className="text-blue-700 underline">Back</Link>
      <h1 className="my-4 text-2xl font-bold">Pending Approvals</h1>
      {error && <p className="text-red-600">{error}</p>}
      {!error && docs.length === 0 && <p>Nothing is waiting for review.</p>}
      <table className="w-full text-left">
        <tbody>
          {docs.map((d) => (
            <tr key={d.id} className="border-t">
              <td className="py-2">{d.code}</td><td>{d.title}</td>
              <td>{d.sensitivity}</td><td>{d.submitter}</td>
              <td className="whitespace-nowrap">
                <button onClick={() => decide(d, 'APPROVED')} className="text-blue-700 underline">Approve</button>
                <button onClick={() => decide(d, 'REJECTED')} className={action}>Reject</button>
                <button onClick={() => history(d)} className={action}>History</button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}