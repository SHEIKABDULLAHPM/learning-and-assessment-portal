import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  LayoutDashboard, Users, BookOpen, Settings, GraduationCap, Layers, CalendarRange, Calendar,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import AppLayout from '../../components/layout/AppLayout';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import { toast } from 'react-hot-toast';

const navItems = [
  { icon: LayoutDashboard, label: 'Dashboard', path: '/admin/dashboard' },
  { icon: Users, label: 'Users', path: '/admin/users' },
  { icon: BookOpen, label: 'Courses', path: '/admin/courses' },
  { icon: Layers, label: 'Assessment Categories', path: '/admin/assessment-categories' },
  { icon: Calendar, label: 'Booking Slots', path: '/admin/booking-slots' },
  { icon: CalendarRange, label: 'Student Bookings', path: '/admin/bookings' },
  { icon: CalendarRange, label: 'Venues & Allocations', path: '/admin/venues' },
  { icon: GraduationCap, label: 'Student Management', path: '/admin/student-management' },
  { icon: Settings, label: 'Settings', path: '/admin/settings' },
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
