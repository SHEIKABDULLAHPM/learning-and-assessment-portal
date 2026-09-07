import { useNavigate } from 'react-router-dom';
import { BookOpen, GraduationCap, Code2, FileCheck } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';

const navItems = [
  { icon: BookOpen, label: 'Available Courses', path: '/student/courses' },
  { icon: GraduationCap, label: 'My Courses', path: '/student/my-courses' },
  { icon: Code2, label: 'Practice', path: '/student/practice' },
  { icon: FileCheck, label: 'Assessment Review', path: '/student/review' },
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
