import { useState } from 'react';
import { toast } from 'react-hot-toast';
import { Save, Settings } from 'lucide-react';

export default function SystemSettingsPage() {
  const [settings, setSettings] = useState({
    siteName: 'Learning & Assessment Portal',
    maxCoursesPerInstructor: '50',
    defaultQuizPassPercentage: '50',
    maxAssessmentAttempts: '3',
    enableSelfRegistration: true,
    enableGoogleAuth: true,
  });

  const handleSave = () => {
    toast.success('Settings saved (placeholder)');
  };

  return (
    <div>
      <div className="mb-6">
        <h1 className="text-2xl font-bold text-gray-900">System Settings</h1>
        <p className="text-gray-500 mt-1">Manage global system configuration</p>
      </div>

      <div className="bg-white rounded-xl shadow-sm border border-gray-200">
        <div className="px-6 py-4 border-b border-gray-100 flex items-center">
          <Settings className="h-5 w-5 text-gray-500 mr-2" />
          <h2 className="text-lg font-semibold text-gray-900">General Settings</h2>
        </div>
        <div className="p-6 space-y-6">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Site Name</label>
              <input
                type="text"
                value={settings.siteName}
                onChange={(e) => setSettings(s => ({ ...s, siteName: e.target.value }))}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Max Courses Per Instructor</label>
              <input
                type="number"
                value={settings.maxCoursesPerInstructor}
                onChange={(e) => setSettings(s => ({ ...s, maxCoursesPerInstructor: e.target.value }))}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Default Quiz Pass Percentage</label>
              <input
                type="number"
                value={settings.defaultQuizPassPercentage}
                onChange={(e) => setSettings(s => ({ ...s, defaultQuizPassPercentage: e.target.value }))}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Max Assessment Attempts</label>
              <input
                type="number"
                value={settings.maxAssessmentAttempts}
                onChange={(e) => setSettings(s => ({ ...s, maxAssessmentAttempts: e.target.value }))}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm"
              />
            </div>
          </div>

          <div className="border-t pt-6">
            <h3 className="text-sm font-semibold text-gray-900 mb-4">Feature Toggles</h3>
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
          </div>

          <div className="border-t pt-6">
            <button
              onClick={handleSave}
              className="px-6 py-2.5 bg-purple-600 text-white rounded-lg hover:bg-purple-700 flex items-center"
            >
              <Save className="h-4 w-4 mr-2" /> Save Settings
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
