import { useState, useEffect } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { LayoutDashboard, BookOpen, LogOut, Code2, ShieldCheck, MessageSquareText, Monitor, User } from 'lucide-react';
import { clsx } from 'clsx';
import { useAuth } from '../../hooks/useAuth';
import api from '../../lib/axios';

const navItems = [
  { icon: LayoutDashboard, label: 'Dashboard', path: '/instructor/dashboard' },
  { icon: BookOpen, label: 'My Courses', path: '/instructor/courses' },
  { icon: Code2, label: 'Practice Problems', path: '/instructor/practice' },
  { icon: ShieldCheck, label: 'Assessments', path: '/instructor/assessments' },
  { icon: MessageSquareText, label: 'Code Reviews', path: '/instructor/assessments/reviews' },
  { icon: Monitor, label: 'Live Monitoring', path: '/instructor/monitoring' },
];

export default function InstructorLayout() {
  const location = useLocation();
  const navigate = useNavigate();
  const { user: authUser, logout } = useAuth();
  const [profile, setProfile] = useState(null);
  const [avatarError, setAvatarError] = useState(false);

  useEffect(() => {
    api.get('/profile/me').then(r => { setProfile(r.data); setAvatarError(false); }).catch(() => {});
  }, []);

  useEffect(() => { setAvatarError(false); }, [profile?.avatarUrl]);

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <div className="flex h-screen bg-gray-100">
      {/* Sidebar */}
      <aside className="w-64 bg-white shadow-md flex flex-col">
        <div className="p-4 border-b">
          <Link to="/instructor/profile" className="flex items-center gap-3 hover:bg-gray-50 -mx-2 px-2 py-2 rounded-lg transition-colors">
            {profile?.avatarUrl && !avatarError ? (
              <img src={profile.avatarUrl} key={profile.avatarUrl} onError={() => setAvatarError(true)}
                alt="" className="h-10 w-10 rounded-full object-cover border-2 border-blue-200" />
            ) : (
              <div className="h-10 w-10 rounded-full bg-gradient-to-br from-blue-400 to-blue-600 flex items-center justify-center text-white text-sm font-bold">
                {(profile?.fullName || authUser?.fullName || 'I').charAt(0).toUpperCase()}
              </div>
            )}
            <div className="min-w-0 flex-1">
              <p className="text-sm font-semibold text-gray-900 truncate">{profile?.fullName || authUser?.fullName || 'Instructor'}</p>
              <p className="text-xs text-gray-500 truncate">{profile?.email || authUser?.email || ''}</p>
            </div>
          </Link>
        </div>
        
        <nav className="flex-1 p-4 space-y-2">
          {navItems.map((item) => (
            <Link
              key={item.path}
              to={item.path}
              className={clsx(
                "flex items-center space-x-3 px-4 py-3 rounded-lg transition-colors",
                location.pathname === item.path || location.pathname.startsWith(item.path + '/')
                  ? "bg-blue-50 text-blue-600" 
                  : "text-gray-600 hover:bg-gray-50"
              )}
            >
              <item.icon className="h-5 w-5" />
              <span className="font-medium">{item.label}</span>
            </Link>
          ))}
        </nav>

        <div className="p-4 border-t space-y-1">
          <Link to="/instructor/profile" className={clsx(
            "flex items-center space-x-3 px-4 py-3 rounded-lg transition-colors",
            location.pathname === "/instructor/profile" ? "bg-blue-50 text-blue-600" : "text-gray-600 hover:bg-gray-50"
          )}>
            <User className="h-5 w-5" />
            <span className="font-medium">Profile</span>
          </Link>
          <button 
            onClick={handleLogout}
            className="flex items-center space-x-3 px-4 py-3 text-red-600 hover:bg-red-50 w-full rounded-lg transition-colors"
          >
            <LogOut className="h-5 w-5" />
            <span className="font-medium">Logout</span>
          </button>
        </div>
      </aside>

      {/* Main Content Area */}
      <main className="flex-1 overflow-auto p-8">
        <Outlet />
      </main>
    </div>
  );
}