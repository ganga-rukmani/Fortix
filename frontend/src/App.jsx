import { BrowserRouter, Routes, Route, Navigate, Link } from 'react-router-dom'
import Login from './pages/Login'
import Upload from './pages/Upload'
import Documents from './pages/Documents'
import AuditLogs from './pages/AuditLogs'
import Users from './pages/Users'
import Versions from './pages/Versions'
import Approvals from './pages/Approvals'

function Home() {
  if (!sessionStorage.getItem('token')) return <Navigate to="/login" />

  function logout() {
    sessionStorage.removeItem('token')
    window.location.href = '/login'
  }

  const link = 'block text-blue-700 underline'

  return (
    <div className="space-y-3 p-6">
      <h1 className="text-2xl font-bold">Dashboard</h1>
      <Link to="/upload" className={link}>Upload document</Link>
      <Link to="/documents" className={link}>View documents</Link>
      <Link to="/approvals" className={link}>Pending approvals</Link>
      <Link to="/audit" className={link}>Audit logs</Link>
      <Link to="/users" className={link}>Manage users</Link>
      <button onClick={logout} className={link}>Log out</button>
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
        <Route path="/documents/:id/versions" element={<Versions />} />
        <Route path="/approvals" element={<Approvals />} />
        <Route path="/audit" element={<AuditLogs />} />
        <Route path="/users" element={<Users />} />
      </Routes>
    </BrowserRouter>
  )
}