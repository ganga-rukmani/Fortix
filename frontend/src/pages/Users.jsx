import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../services/api'

const ROLES = ['AUTHORIZED_OFFICER', 'DOCUMENT_MANAGER', 'LEGAL_OFFICER', 'AUDITOR', 'SYSTEM_ADMIN']

export default function Users() {
  const [users, setUsers] = useState([])
  const [message, setMessage] = useState('')

  const load = () => api.get('/users')
    .then((res) => setUsers(res.data))
    .catch(() => setMessage('Only an administrator can manage users.'))

  useEffect(() => { load() }, [])

  async function create(e) {
    e.preventDefault()
    const form = e.target
    try {
      await api.post('/users', Object.fromEntries(new FormData(form)))
      setMessage('User created')
      form.reset()
      load()
    } catch (err) {
      setMessage(err.response?.status === 409
        ? 'Username or email already exists'
        : 'Could not create user')
    }
  }

  async function toggle(u) {
    try {
      await api.put(`/users/${u.id}/active`, null, { params: { value: !u.active } })
      load()
    } catch {
      setMessage('Could not update user')
    }
  }

  const field = 'w-full rounded border border-gray-300 p-2'

  return (
    <div className="p-6">
      <Link to="/" className="text-blue-700 underline">Back</Link>
      <h1 className="my-4 text-2xl font-bold">Users</h1>
      <form onSubmit={create} className="mb-6 max-w-md space-y-3">
        <input className={field} name="username" placeholder="Username" required />
        <input className={field} name="fullName" placeholder="Full name" required />
        <input className={field} name="email" type="email" placeholder="Email" required />
        <input className={field} name="password" type="password" minLength="8" maxLength="72"
               placeholder="Password (8+ characters)" required />
        <select className={field} name="role">
          {ROLES.map((r) => <option key={r}>{r}</option>)}
        </select>
        <button className="rounded bg-blue-700 px-4 py-2 text-white">Create user</button>
      </form>
      {message && <p className="mb-4">{message}</p>}
      <table className="w-full text-left">
        <tbody>
          {users.map((u) => (
            <tr key={u.id} className="border-t">
              <td className="py-2">{u.username}</td><td>{u.name}</td><td>{u.roles}</td>
              <td>{u.active ? 'Active' : 'Inactive'}</td>
              <td>
                {u.username !== 'admin' && (
                  <button onClick={() => toggle(u)} className="text-blue-700 underline">
                    {u.active ? 'Deactivate' : 'Activate'}
                  </button>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}