import { useNavigate } from 'react-router-dom';
import { LayoutDashboard, BookOpen, GraduationCap, Code2 } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';

const navItems = [
  { icon: LayoutDashboard, label: 'Dashboard', path: '/student/dashboard' },
  { icon: BookOpen, label: 'Available Courses', path: '/student/courses' },
  { icon: GraduationCap, label: 'My Courses', path: '/student/my-courses' },
  { icon: Code2, label: 'Practice', path: '/student/practice' },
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
