import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import api from '../services/api'

export default function Login() {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const navigate = useNavigate()

  async function submit(e) {
    e.preventDefault()
    setError('')
    try {
      const { data } = await api.post('/auth/login', { username, password })
      sessionStorage.setItem('token', data.token)
      navigate('/')
    } catch (err) {
      setError(err.response?.status === 401
        ? 'Wrong username or password'
        : 'Could not reach the server')
    }
  }

  const field = 'w-full rounded border border-gray-300 p-2'

  return (
    <div className="flex min-h-screen items-center justify-center bg-gray-100">
      <form onSubmit={submit} className="w-80 space-y-4 rounded-lg bg-white p-6 shadow">
        <h1 className="text-2xl font-bold">FORTIX</h1>
        <input className={field} placeholder="Username" value={username}
               onChange={(e) => setUsername(e.target.value)} required />
        <input className={field} type="password" placeholder="Password" value={password}
               onChange={(e) => setPassword(e.target.value)} required />
        {error && <p className="text-sm text-red-600">{error}</p>}
        <button className="w-full rounded bg-blue-700 p-2 text-white">Log in</button>
      </form>
    </div>
  )
}