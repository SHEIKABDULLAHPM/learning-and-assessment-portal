import { useQuery } from '@tanstack/react-query';
import { useAuth } from '../../hooks/useAuth';
import { getProfile } from '../../features/user/userService';
import { assetUrl } from '../../lib/assets';
import portalLogo from '../../assets/portal-logo.png';

export default function AssessmentTopHeader() {
  const { user: authUser } = useAuth();
  const { data: profile } = useQuery({
    queryKey: ['profile'],
    queryFn: getProfile,
  });

  // STU-026a: never leak a previous profile's identity as a fallback — neutral
  // label/initial while profile + auth user are both unavailable.
  const studentName = profile?.fullName || authUser?.fullName || 'Student';
  const avatarUrl = profile?.avatarUrl ? assetUrl(profile.avatarUrl) : null;
  const initial = studentName ? studentName.charAt(0).toUpperCase() : 'S';

  return (
    <header className="h-16 w-full border-b border-gray-100 bg-white px-6 sm:px-8 flex items-center justify-between shrink-0 shadow-xs z-30">
      {/* Brand Logo only on Left */}
      <div className="flex items-center gap-3">
        <img
          src={portalLogo}
          alt="SkillStreak Logo"
          className="h-8 w-8 object-contain shrink-0"
        />
        <span className="font-bold text-lg text-slate-900 tracking-tight">
          SkillStreak
        </span>
      </div>

      {/* Student Profile only on Right */}
      <div className="flex items-center gap-3">
        <div className="flex items-center gap-2.5">
          {avatarUrl ? (
            <img
              src={avatarUrl}
              alt={studentName}
              className="h-8 w-8 rounded-lg object-cover border border-violet-200 shadow-xs"
            />
          ) : (
            <div className="h-8 w-8 rounded-lg bg-gradient-to-tr from-violet-600 to-indigo-600 flex items-center justify-center text-white font-bold text-sm shadow-xs">
              {initial}
            </div>
          )}
          <span className="font-bold text-xs sm:text-sm text-slate-900 tracking-tight uppercase">
            {studentName}
          </span>
        </div>
      </div>
    </header>
  );
}
