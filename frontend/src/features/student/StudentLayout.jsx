import { useNavigate } from 'react-router-dom';
import { LayoutGrid, PlaySquare, Code2, ClipboardCheck } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';

const navItems = [
  { icon: LayoutGrid, label: 'Available Courses', path: '/student/courses' },
  { icon: PlaySquare, label: 'My Course', path: '/student/my-courses' },
  { icon: Code2, label: 'Practice Mode', path: '/student/practice' },
  { icon: ClipboardCheck, label: 'Assessment Review', path: '/student/review' },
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
