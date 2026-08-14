import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  LayoutDashboard, Users, BookOpen, ShieldCheck, Settings, GraduationCap, Layers,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import { toast } from 'react-hot-toast';

const navItems = [
  { icon: LayoutDashboard, label: 'Dashboard', path: '/admin/dashboard' },
  { icon: Users, label: 'User Management', path: '/admin/users' },
  { icon: BookOpen, label: 'Assign Courses & Assessments', path: '/admin/courses-assessments' },
  { icon: Layers, label: 'Assessment Categories', path: '/admin/assessment-categories' },
  { icon: GraduationCap, label: 'Enrollments', path: '/admin/enrollments' },
  { icon: Settings, label: 'System Settings', path: '/admin/settings' },
];

export default function AdminLayout() {
  const navigate = useNavigate();
  const { logout } = useAuth();
  const [showLogoutConfirm, setShowLogoutConfirm] = useState(false);

  const handleLogout = async () => {
    await logout();
    toast.success('Logged out successfully');
    navigate('/login');
  };

  return (
    <>
      <AppLayout
        navItems={navItems}
        role="Admin"
        roleLabel="Administrator"
        profilePath="/admin/profile"
        onLogout={() => setShowLogoutConfirm(true)}
      />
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
    </>
  );
}
