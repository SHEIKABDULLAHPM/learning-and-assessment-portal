import { useNavigate } from 'react-router-dom';
import { LayoutGrid, PlaySquare, Code2 } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';

// The student code-review loop (request, comment, instructor reply) lives on each
// assessment's result page, where review eligibility is already shown, so there is no
// separate "Assessment Review" list screen.
const navItems = [
  { icon: LayoutGrid, label: 'Available Courses', path: '/student/courses' },
  { icon: PlaySquare, label: 'My Course', path: '/student/my-courses' },
  { icon: Code2, label: 'Practice Mode', path: '/student/practice' },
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
