import { useNavigate } from 'react-router-dom';
import { LayoutDashboard, Eye } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';

const navItems = [
  { icon: LayoutDashboard, label: 'Dashboard', path: '/faculty/dashboard' },
  { icon: Eye, label: 'Live Monitoring', path: '/faculty/proctoring' },
];

export default function FacultyLayout() {
  const navigate = useNavigate();
  const { logout } = useAuth();

  const handleLogout = async () => {
    await logout();
    navigate('/faculty/login');
  };

  return (
    <AppLayout
      navItems={navItems}
      role="Faculty"
      roleLabel="Faculty"
      profilePath="/faculty/profile"
      onLogout={handleLogout}
    />
  );
}
