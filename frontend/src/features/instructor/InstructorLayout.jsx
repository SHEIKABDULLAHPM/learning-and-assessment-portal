import { useNavigate, useLocation } from 'react-router-dom';
import {
  LayoutDashboard, BookOpen, Code2, Monitor, MessageSquareText, ShieldCheck,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';

const navItems = [
  { icon: LayoutDashboard, label: 'Dashboard', path: '/instructor/dashboard' },
  { icon: BookOpen, label: 'My Courses', path: '/instructor/courses' },
  { icon: ShieldCheck, label: 'My Assessments', path: '/instructor/assessments' },
  { icon: MessageSquareText, label: 'Code Reviews', path: '/instructor/assessments/reviews' },
  { icon: Monitor, label: 'Live Monitoring', path: '/instructor/monitoring' },
  { icon: Code2, label: 'Practice', path: '/instructor/practice' },
];

export default function InstructorLayout() {
  const navigate = useNavigate();
  const { logout } = useAuth();

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <AppLayout
      navItems={navItems}
      role="Instructor"
      roleLabel="Instructor"
      profilePath="/instructor/profile"
      onLogout={handleLogout}
    />
  );
}
