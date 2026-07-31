import { useState, useEffect } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import { toast } from 'react-hot-toast';
import { Save, Settings, Loader2 } from 'lucide-react';
import api from '../../lib/axios';

export default function SystemSettingsPage() {
  const [settings, setSettings] = useState({
    enableSelfRegistration: true,
    enableGoogleAuth: false,
  });

  const { data, isLoading } = useQuery({
    queryKey: ['system-settings'],
    queryFn: () => api.get('/admin/settings').then(r => r.data),
  });

  useEffect(() => {
    if (data) {
      setSettings({
        enableSelfRegistration: data.enableSelfRegistration ?? true,
        enableGoogleAuth: data.enableGoogleAuth ?? false,
      });
    }
  }, [data]);

  const saveMutation = useMutation({
    mutationFn: (data) => api.put('/admin/settings', data),
    onSuccess: () => {
      toast.success('Settings saved');
    },
    onError: (err) => toast.error(err.response?.data?.message || 'Failed to save settings'),
  });

  const handleSave = () => {
    saveMutation.mutate(settings);
  };

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-20">
        <Loader2 className="h-8 w-8 animate-spin text-gray-400" />
      </div>
    );
  }

  return (
    <div>
      <div className="mb-6">
        <h1 className="text-2xl font-bold text-gray-900">System Settings</h1>
        <p className="text-gray-500 mt-1">Manage global system configuration</p>
      </div>

      <div className="bg-white rounded-xl shadow-sm border border-gray-200">
        <div className="px-6 py-4 border-b border-gray-100 flex items-center">
          <Settings className="h-5 w-5 text-gray-500 mr-2" />
          <h2 className="text-lg font-semibold text-gray-900">Feature Toggles</h2>
        </div>
        <div className="p-6 space-y-6">
          <div className="space-y-4">
            <label className="flex items-center">
              <input
                type="checkbox"
                checked={settings.enableSelfRegistration}
                onChange={(e) => setSettings(s => ({ ...s, enableSelfRegistration: e.target.checked }))}
                className="h-4 w-4 text-purple-600 rounded border-gray-300"
              />
              <span className="ml-3 text-sm text-gray-700">Enable Self Registration</span>
            </label>
            <label className="flex items-center">
              <input
                type="checkbox"
                checked={settings.enableGoogleAuth}
                onChange={(e) => setSettings(s => ({ ...s, enableGoogleAuth: e.target.checked }))}
                className="h-4 w-4 text-purple-600 rounded border-gray-300"
              />
              <span className="ml-3 text-sm text-gray-700">Enable Google Authentication</span>
            </label>
          </div>

          <div className="border-t pt-6">
            <button
              onClick={handleSave}
              disabled={saveMutation.isPending}
              className="px-6 py-2.5 bg-purple-600 text-white rounded-lg hover:bg-purple-700 flex items-center disabled:opacity-50"
            >
              {saveMutation.isPending ? (
                <Loader2 className="h-4 w-4 mr-2 animate-spin" />
              ) : (
                <Save className="h-4 w-4 mr-2" />
              )}
              Save Settings
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
