import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import api from '../services/api'

export default function Versions() {
  const { id } = useParams()
  const [versions, setVersions] = useState([])
  const [message, setMessage] = useState('')

  const load = () => api.get(`/documents/${id}/versions`)
    .then((res) => setVersions(res.data))
    .catch(() => setMessage('You do not have permission to view versions.'))

  useEffect(() => { load() }, [id])

  async function upload(e) {
    e.preventDefault()
    const form = e.target
    setMessage('Uploading...')
    try {
      const { data } = await api.post(`/documents/${id}/versions`, new FormData(form))
      setMessage(`Version ${data.version} uploaded`)
      form.reset()
      load()
    } catch {
      setMessage('Upload failed')
    }
  }

  async function download(v) {
    try {
      const { data } = await api.get(`/documents/${id}/versions/${v.id}/download`,
        { responseType: 'blob' })
      const link = document.createElement('a')
      link.href = URL.createObjectURL(data)
      link.download = v.filename
      link.click()
      URL.revokeObjectURL(link.href)
    } catch {
      setMessage('Download failed')
    }
  }

  const field = 'w-full rounded border border-gray-300 p-2'

  return (
    <div className="p-6">
      <Link to="/documents" className="text-blue-700 underline">Back</Link>
      <h1 className="my-4 text-2xl font-bold">Version History</h1>
      <form onSubmit={upload} className="mb-6 max-w-md space-y-3">
        <input className={field} name="description" placeholder="What changed in this version?" />
        <input className={field} type="file" name="file"
               accept=".pdf,.doc,.docx,.jpg,.jpeg,.png" required />
        <button className="rounded bg-blue-700 px-4 py-2 text-white">Upload new version</button>
      </form>
      {message && <p className="mb-4">{message}</p>}
      <table className="w-full text-left">
        <thead>
          <tr><th>Version</th><th>File</th><th>Uploaded by</th><th>Time</th><th>Notes</th><th></th></tr>
        </thead>
        <tbody>
          {versions.map((v, i) => (
            <tr key={v.id} className="border-t">
              <td className="py-2">{v.version}{i === 0 ? ' (current)' : ''}</td>
              <td>{v.filename}</td><td>{v.uploader}</td>
              <td>{new Date(v.time).toLocaleString()}</td><td>{v.description}</td>
              <td><button onClick={() => download(v)} className="text-blue-700 underline">Download</button></td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}