import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../services/api'

export default function Documents() {
  const [docs, setDocs] = useState([])
  const [q, setQ] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    api.get('/documents', { params: { q } })
      .then((res) => { setDocs(res.data); setError('') })
      .catch(() => setError('Could not load documents. Try logging in again.'))
  }, [q])

  async function download(doc) {
    try {
      const { data } = await api.get(`/documents/${doc.id}/download`, { responseType: 'blob' })
      const link = document.createElement('a')
      link.href = URL.createObjectURL(data)
      link.download = doc.filename
      link.click()
      URL.revokeObjectURL(link.href)
    } catch {
      setError('Download failed')
    }
  }

  async function verify(doc) {
    try {
      const { data } = await api.post(`/integrity/${doc.id}`)
      alert(`${doc.code}: ${data.result}`)
    } catch {
      alert('Verification failed or not permitted')
    }
  }

  async function share(doc) {
    const username = prompt('Share with which username?')
    if (!username) return
    const days = prompt('Expire after how many days? Leave empty for no expiry.')
    if (days === null) return
    try {
      await api.post(`/documents/${doc.id}/share`, null,
        { params: { username, days: days || undefined } })
      alert('Shared')
    } catch {
      alert('Could not share. Check the username and your permission.')
    }
  }

  async function unshare(doc) {
    const username = prompt('Remove access for which username?')
    if (!username) return
    try {
      await api.delete(`/documents/${doc.id}/share`, { params: { username } })
      alert('Access removed')
    } catch {
      alert('Could not remove access')
    }
  }

  const action = 'ml-3 text-blue-700 underline'

  return (
    <div className="p-6">
      <Link to="/" className="text-blue-700 underline">Back</Link>
      <h1 className="my-4 text-2xl font-bold">Documents</h1>
      <input className="mb-4 w-full max-w-md rounded border border-gray-300 p-2"
             placeholder="Search title or reference" value={q}
             onChange={(e) => setQ(e.target.value)} />
      {error && <p className="text-red-600">{error}</p>}
      <div className="overflow-x-auto">
        <table className="w-full text-left">
          <thead>
            <tr><th>Reference</th><th>Title</th><th>Category</th><th>Sensitivity</th><th></th></tr>
          </thead>
          <tbody>
            {docs.map((d) => (
              <tr key={d.id} className="border-t">
                <td className="py-2">{d.code}</td><td>{d.title}</td>
                <td>{d.category}</td><td>{d.sensitivity}</td>
                <td className="whitespace-nowrap">
                  <button onClick={() => download(d)} className="text-blue-700 underline">Download</button>
                  <button onClick={() => verify(d)} className={action}>Verify</button>
                  <button onClick={() => share(d)} className={action}>Share</button>
                  <button onClick={() => unshare(d)} className={action}>Unshare</button>
                  <Link to={`/documents/${d.id}/versions`} className={action}>Versions</Link>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}