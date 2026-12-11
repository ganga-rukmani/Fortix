import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../services/api'

export default function Upload() {
  const [options, setOptions] = useState({ categories: [], departments: [] })
  const [message, setMessage] = useState('')

  useEffect(() => {
    api.get('/documents/options')
      .then((res) => setOptions(res.data))
      .catch(() => setMessage('Could not load options. Try logging in again.'))
  }, [])

  async function submit(e) {
    e.preventDefault()
    const form = e.target
    setMessage('Uploading...')
    try {
      const { data } = await api.post('/documents/upload', new FormData(form))
      setMessage(`Document uploaded successfully. Reference: ${data.code}`)
      form.reset()
    } catch (err) {
      setMessage(`Upload failed (${err.response?.status ?? 'no response'})`)
    }
  }

  const field = 'w-full rounded border border-gray-300 p-2'

  return (
    <div className="mx-auto max-w-lg p-6">
      <Link to="/" className="text-blue-700 underline">Back</Link>
      <h1 className="my-4 text-2xl font-bold">Upload Document</h1>
      <form onSubmit={submit} className="space-y-3">
        <input className={field} name="title" placeholder="Title" required />
        <textarea className={field} name="description" placeholder="Description" />
        <select className={field} name="categoryId" required>
          {options.categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
        <select className={field} name="departmentId" required>
          {options.departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
        </select>
        <select className={field} name="sensitivity" defaultValue="INTERNAL">
          {['PUBLIC', 'INTERNAL', 'CONFIDENTIAL', 'RESTRICTED'].map((s) => <option key={s}>{s}</option>)}
        </select>
        <input className={field} type="date" name="documentDate" />
        <input className={field} name="caseReference" placeholder="Case reference (optional)" />
        <input className={field} type="file" name="file"
               accept=".pdf,.doc,.docx,.jpg,.jpeg,.png" required />
        <button className="w-full rounded bg-blue-700 p-2 text-white">Upload</button>
      </form>
      {message && <p className="mt-4 break-all">{message}</p>}
    </div>
  )
}