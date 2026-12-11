import { BrowserRouter, Routes, Route, Navigate, Link } from 'react-router-dom'
import Login from './pages/Login'
import Upload from './pages/Upload'
import Documents from './pages/Documents'

function Home() {
  if (!sessionStorage.getItem('token')) return <Navigate to="/login" />

  function logout() {
    sessionStorage.removeItem('token')
    window.location.href = '/login'
  }

  return (
    <div className="p-6">
      <h1 className="text-2xl font-bold">Dashboard</h1>
      <Link to="/upload" className="mt-4 block text-blue-700 underline">Upload document</Link>
      <Link to="/documents" className="block text-blue-700 underline">View documents</Link>
      <button onClick={logout} className="mt-4 text-blue-700 underline">Log out</button>
    </div>
  )
}

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route path="/" element={<Home />} />
        <Route path="/upload" element={<Upload />} />
        <Route path="/documents" element={<Documents />} />
      </Routes>
    </BrowserRouter>
  )
}