import { useState, useEffect } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { LayoutDashboard, Users, BookOpen, ShieldCheck, Settings, LogOut, GraduationCap, User } from 'lucide-react';
import { clsx } from 'clsx';
import { useAuth } from '../../hooks/useAuth';
import api from '../../lib/axios';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import { toast } from 'react-hot-toast';

const navItems = [
  { icon: LayoutDashboard, label: 'Dashboard', path: '/admin/dashboard' },
  { icon: Users, label: 'User Management', path: '/admin/users' },
  { icon: BookOpen, label: 'Courses & Assessments', path: '/admin/courses-assessments' },
  { icon: GraduationCap, label: 'Enrollments', path: '/admin/enrollments' },
  { icon: Settings, label: 'System Settings', path: '/admin/settings' },
];

export default function AdminLayout() {
  const location = useLocation();
  const navigate = useNavigate();
  const { user: authUser, logout } = useAuth();
  const [showLogoutConfirm, setShowLogoutConfirm] = useState(false);
  const [profile, setProfile] = useState(null);
  const [avatarError, setAvatarError] = useState(false);

  useEffect(() => {
    api.get('/profile/me').then(r => { setProfile(r.data); setAvatarError(false); }).catch(() => {});
  }, []);

  useEffect(() => { setAvatarError(false); }, [profile?.avatarUrl]);

  const handleLogout = async () => {
    await logout();
    toast.success('Logged out successfully');
    navigate('/login');
  };

  return (
    <div className="flex h-screen bg-gray-100">
      <aside className="w-64 bg-white shadow-md flex flex-col">
        <div className="p-4 border-b">
          <Link to="/admin/profile" className="flex items-center gap-3 hover:bg-gray-50 -mx-2 px-2 py-2 rounded-lg transition-colors">
            {profile?.avatarUrl && !avatarError ? (
              <img src={profile.avatarUrl} key={profile.avatarUrl} onError={() => setAvatarError(true)}
                alt="" className="h-10 w-10 rounded-full object-cover border-2 border-purple-200" />
            ) : (
              <div className="h-10 w-10 rounded-full bg-gradient-to-br from-purple-400 to-purple-600 flex items-center justify-center text-white text-sm font-bold">
                {(profile?.fullName || authUser?.fullName || 'A').charAt(0).toUpperCase()}
              </div>
            )}
            <div className="min-w-0 flex-1">
              <p className="text-sm font-semibold text-gray-900 truncate">{profile?.fullName || authUser?.fullName || 'Admin'}</p>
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
                  ? "bg-purple-50 text-purple-600"
                  : "text-gray-600 hover:bg-gray-50"
              )}
            >
              <item.icon className="h-5 w-5" />
              <span className="font-medium">{item.label}</span>
            </Link>
          ))}
        </nav>

        <div className="p-4 border-t space-y-1">
          <Link to="/admin/profile" className={clsx(
            "flex items-center space-x-3 px-4 py-3 rounded-lg transition-colors",
            location.pathname === "/admin/profile" ? "bg-purple-50 text-purple-600" : "text-gray-600 hover:bg-gray-50"
          )}>
            <User className="h-5 w-5" />
            <span className="font-medium">Profile</span>
          </Link>
          <button
            onClick={() => setShowLogoutConfirm(true)}
            className="flex items-center space-x-3 px-4 py-3 text-red-600 hover:bg-red-50 w-full rounded-lg transition-colors"
          >
            <LogOut className="h-5 w-5" />
            <span className="font-medium">Logout</span>
          </button>
        </div>

        <ConfirmDialog
          isOpen={showLogoutConfirm}
          onClose={() => setShowLogoutConfirm(false)}
          onConfirm={async () => {
            setShowLogoutConfirm(false);
            await handleLogout();
          }}
          title="Logout"
          message="Are you sure you want to logout of the admin panel?"
          confirmLabel="Logout"
          variant="primary"
        />
      </aside>

      <main className="flex-1 overflow-auto p-8">
        <Outlet />
      </main>
    </div>
  );
}
