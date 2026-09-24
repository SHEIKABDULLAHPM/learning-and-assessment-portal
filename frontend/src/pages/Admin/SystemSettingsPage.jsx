import { useState, useEffect } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import { Settings, Save, Loader2 } from 'lucide-react';
import PageHeader from '../../components/common/PageHeader';
import LoadingSpinner from '../../components/common/LoadingSpinner';
import Button from '../../components/ui/Button';
import api from '../../lib/axios';

export default function SystemSettingsPage() {
  const [settings, setSettings] = useState({
    enableSelfRegistration: true,
    enableGoogleAuth: false,
    bookingSlotCleanupHours: 24,
  });

  const { data, isLoading } = useQuery({
    queryKey: ['system-settings'],
    queryFn: () => api.get('/admin/settings').then((r) => r.data),
  });

  useEffect(() => {
    if (data) {
      setSettings({
        enableSelfRegistration: data.enableSelfRegistration ?? true,
        enableGoogleAuth: data.enableGoogleAuth ?? false,
        bookingSlotCleanupHours: data.bookingSlotCleanupHours ?? 24,
      });
    }
  }, [data]);

  const saveMutation = useMutation({
    mutationFn: (data) => api.put('/admin/settings', data),
    onSuccess: () => toast.success('Settings saved'),
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to save settings'),
  });

  const handleSave = () => saveMutation.mutate(settings);

  if (isLoading) return <LoadingSpinner message="Loading settings..." className="h-64" />;

  return (
    <div>
      <PageHeader
        title="Settings"
        subtitle="Manage global system configuration"
        variant="hero"
        eyebrow="System Settings"
        icon={Settings}
      />

      <div className="bg-white rounded-2xl border border-gray-200 shadow-sm overflow-hidden">
        <div className="px-6 py-4 border-b border-gray-100">
          <h2 className="text-base font-semibold text-gray-900">Feature Toggles</h2>
          <p className="text-xs text-gray-500 mt-0.5">Control system-wide features and capabilities</p>
        </div>
        <div className="p-6 space-y-5">
          <label className="flex items-center gap-3 p-3 rounded-xl hover:bg-gray-50 transition-colors cursor-pointer">
            <input
              type="checkbox"
              checked={settings.enableSelfRegistration}
              onChange={(e) => setSettings((s) => ({ ...s, enableSelfRegistration: e.target.checked }))}
              className="h-4 w-4 text-indigo-600 rounded border-gray-300 focus:ring-indigo-500"
            />
            <div>
              <span className="text-sm font-medium text-gray-900">Enable Self Registration</span>
              <p className="text-xs text-gray-500 mt-0.5">Allow students to create their own accounts</p>
            </div>
          </label>
          <label className="flex items-center gap-3 p-3 rounded-xl hover:bg-gray-50 transition-colors cursor-pointer">
            <input
              type="checkbox"
              checked={settings.enableGoogleAuth}
              onChange={(e) => setSettings((s) => ({ ...s, enableGoogleAuth: e.target.checked }))}
              className="h-4 w-4 text-indigo-600 rounded border-gray-300 focus:ring-indigo-500"
            />
            <div>
              <span className="text-sm font-medium text-gray-900">Enable Google Authentication</span>
              <p className="text-xs text-gray-500 mt-0.5">Allow users to sign in with their Google account</p>
            </div>
          </label>

          <div className="p-3 rounded-xl bg-gray-50/60 border border-gray-100 flex items-start gap-4">
            <div className="flex-1">
              <label htmlFor="booking-slot-cleanup-hours" className="text-sm font-medium text-gray-900">
                Expired Booking Slot Cleanup Period (hours)
              </label>
              <p className="text-xs text-gray-500 mt-0.5">
                Expired booking slots are automatically removed this many hours after their end time,
                along with their stale student bookings. Set to 0 to keep expired slots (disabled).
              </p>
            </div>
            <input
              id="booking-slot-cleanup-hours"
              type="number"
              min={0}
              value={settings.bookingSlotCleanupHours}
              onChange={(e) => setSettings((s) => ({ ...s, bookingSlotCleanupHours: Math.max(0, Number(e.target.value)) }))}
              className="h-9 w-24 rounded-lg border border-gray-300 px-3 text-sm focus:ring-indigo-500 focus:border-indigo-500"
            />
          </div>

          <div className="border-t border-gray-100 pt-5">
            <Button
              onClick={handleSave}
              loading={saveMutation.isPending}
            >
              <Save className="h-4 w-4" /> Save Settings
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
}
