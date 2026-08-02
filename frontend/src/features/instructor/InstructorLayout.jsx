import { useNavigate } from 'react-router-dom';
import {
  LayoutDashboard, BookOpen, Code2, ShieldCheck,
  MessageSquareText, Monitor,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';

const navItems = [
  { icon: LayoutDashboard, label: 'Dashboard', path: '/instructor/dashboard' },
  { icon: BookOpen, label: 'My Courses', path: '/instructor/courses' },
  { icon: Code2, label: 'Practice Problems', path: '/instructor/practice' },
  { icon: ShieldCheck, label: 'Assessments', path: '/instructor/assessments' },
  { icon: MessageSquareText, label: 'Code Reviews', path: '/instructor/assessments/reviews' },
  { icon: Monitor, label: 'Live Monitoring', path: '/instructor/monitoring' },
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
