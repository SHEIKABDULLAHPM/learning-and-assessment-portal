import { useNavigate } from 'react-router-dom';
import { LayoutDashboard, LayoutGrid, PlaySquare, Code2, MessageSquareCode } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';

const navItems = [
  { icon: LayoutGrid, label: 'Available Courses', path: '/student/courses' },
  { icon: PlaySquare, label: 'My Course', path: '/student/my-courses' },
  { icon: MessageSquareCode, label: 'Code Review', path: '/student/code-reviews' },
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
      roleLabel="STUDENT"
      profilePath="/student/profile"
      onLogout={handleLogout}
    />
  );
}
