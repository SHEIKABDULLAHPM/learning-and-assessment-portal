import { useNavigate } from 'react-router-dom';
import { LayoutDashboard, BookOpen, Code2, ShieldCheck, BarChart3 } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';

const navItems = [
  { icon: LayoutDashboard, label: 'Dashboard', path: '/student/dashboard' },
  { icon: BookOpen, label: 'Courses', path: '/student/courses' },
  { icon: Code2, label: 'Practice', path: '/student/practice' },
  { icon: ShieldCheck, label: 'Assessments', path: '/student/assessments' },
  { icon: BarChart3, label: 'My Results', path: '/student/my-results' },
];

export default function StudentLayout() {
  const navigate = useNavigate();
  const { logout } = useAuth();

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <AppLayout
      navItems={navItems}
      role="Student"
      roleLabel="Student"
      profilePath="/student/profile"
      onLogout={handleLogout}
    />
  );
}
