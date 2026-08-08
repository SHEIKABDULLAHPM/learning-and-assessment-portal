import { useEffect, useState } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import { GraduationCap, LogOut, User, Menu, X } from 'lucide-react';
import { cn } from '../../lib/utils';
import { assetUrl } from '../../lib/assets';
import { useAuth } from '../../hooks/useAuth';
import api from '../../lib/axios';
import Button from '../ui/Button';

/**
 * Shared application shell with a unified premium sidebar.
 *
 * Responsive behaviour:
 * - Desktop (>= lg): fixed slim sidebar on the left.
 * - Mobile (< lg): sidebar collapses to an off-canvas drawer opened from a
 *   top bar hamburger; an overlay backdrop closes it. Selecting a nav item
 *   auto-closes the drawer.
 *
 * @param {{
 *   navItems: { icon: React.ElementType, label: string, path: string }[],
 *   role: string,                     // display name e.g. "Student"
 *   roleLabel: string,                // badge text e.g. "STUDENT"
 *   profilePath: string,
 *   onLogout: () => Promise<void> | void,
 *   children?: React.ReactNode,
 * }} props
 */
export default function AppLayout({
  navItems,
  role,
  roleLabel,
  profilePath,
  onLogout,
  children,
}) {
  const location = useLocation();
  const { user: authUser } = useAuth();
  const [profile, setProfile] = useState(null);
  const [avatarError, setAvatarError] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);

  useEffect(() => {
    api.get('/profile/me').then(r => { setProfile(r.data); setAvatarError(false); }).catch(() => {});
  }, []);

  useEffect(() => { setAvatarError(false); }, [profile?.avatarUrl]);

  // Close the mobile drawer on navigation and lock body scroll while open.
  useEffect(() => {
    setDrawerOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    document.body.style.overflow = drawerOpen ? 'hidden' : '';
    return () => { document.body.style.overflow = ''; };
  }, [drawerOpen]);

  const isActive = (path) =>
    location.pathname === path || location.pathname.startsWith(path + '/');

  const displayName = profile?.fullName || authUser?.fullName || role;
  const email = profile?.email || authUser?.email || '';

  const brand = (
    <div className="h-16 px-4 lg:px-5 flex items-center gap-3 border-b border-gray-100 shrink-0">
      <div className="h-9 w-9 rounded-xl bg-gradient-to-br from-indigo-500 to-violet-600 flex items-center justify-center shadow-md shadow-indigo-500/30">
        <GraduationCap className="h-5 w-5 text-white" />
      </div>
      <div className="leading-tight">
        <p className="text-sm font-bold text-gray-900">LearnSphere</p>
        <p className="text-[11px] text-gray-400 font-medium tracking-wide uppercase">Portal</p>
      </div>
    </div>
  );

  const nav = (closeOnClick) => (
    <>
      <nav className="flex-1 py-4 px-3 space-y-1 overflow-y-auto">
        <p className="px-3 pb-2 text-[11px] font-semibold text-gray-400 uppercase tracking-wider">
          Menu
        </p>
        {navItems.map((item) => {
          const active = isActive(item.path);
          return (
            <Link
              key={item.path}
              to={item.path}
              onClick={closeOnClick}
              className={cn(
                'group relative flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium transition-all duration-200',
                active
                  ? 'bg-indigo-50 text-indigo-700'
                  : 'text-gray-600 hover:bg-gray-50 hover:text-gray-900'
              )}
            >
              {active && (
                <span className="absolute left-0 top-1/2 -translate-y-1/2 h-6 w-1 rounded-r-full bg-indigo-600" />
              )}
              <item.icon
                className={cn(
                  'h-5 w-5 shrink-0 transition-colors',
                  active ? 'text-indigo-600' : 'text-gray-400 group-hover:text-gray-600'
                )}
              />
              <span>{item.label}</span>
            </Link>
          );
        })}

        <p className="px-3 pt-5 pb-2 text-[11px] font-semibold text-gray-400 uppercase tracking-wider">
          Account
        </p>
        <Link
          to={profilePath}
          onClick={closeOnClick}
          className={cn(
            'group relative flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium transition-all duration-200',
            isActive(profilePath)
              ? 'bg-indigo-50 text-indigo-700'
              : 'text-gray-600 hover:bg-gray-50 hover:text-gray-900'
          )}
        >
          {isActive(profilePath) && (
            <span className="absolute left-0 top-1/2 -translate-y-1/2 h-6 w-1 rounded-r-full bg-indigo-600" />
          )}
          <User className="h-5 w-5 shrink-0 text-gray-400 group-hover:text-gray-600" />
          <span>Profile</span>
        </Link>
        <Button
          variant="ghost"
          onClick={onLogout}
          className="w-full justify-start px-3 py-2.5 text-sm font-medium text-red-600 hover:bg-red-50 hover:text-red-700 gap-3"
        >
          <LogOut className="h-5 w-5" />
          <span>Logout</span>
        </Button>
      </nav>

      {/* User card */}
      <div className="p-3 border-t border-gray-100 shrink-0">
        <div className="flex items-center gap-3 rounded-xl p-2.5 bg-gray-50 hover:bg-gray-100 transition-colors">
          {profile?.avatarUrl && !avatarError ? (
            <img
              src={assetUrl(profile.avatarUrl)}
              key={profile.avatarUrl}
              onError={() => setAvatarError(true)}
              alt=""
              className="h-10 w-10 rounded-full object-cover ring-2 ring-white shadow-sm"
            />
          ) : (
            <div className="h-10 w-10 rounded-full bg-gradient-to-br from-indigo-500 to-violet-600 flex items-center justify-center text-white text-sm font-bold shadow-sm shrink-0">
              {displayName.charAt(0).toUpperCase()}
            </div>
          )}
          <div className="min-w-0 flex-1">
            <p className="text-sm font-semibold text-gray-900 truncate">{displayName}</p>
            <span className="text-[10px] font-semibold uppercase tracking-wider text-indigo-600">
              {roleLabel || role}
            </span>
          </div>
        </div>
      </div>
    </>
  );

  return (
    <div className="flex flex-col lg:flex-row h-screen bg-slate-50">
      {/* ─── Mobile top bar ───────────────────────────────────── */}
      <header className="lg:hidden flex items-center justify-between h-14 px-4 bg-white border-b border-gray-200 shrink-0 z-30">
        <button
          onClick={() => setDrawerOpen(true)}
          className="p-2 -ml-1 rounded-lg text-gray-600 hover:bg-gray-100 transition-colors"
          aria-label="Open menu"
        >
          <Menu className="h-6 w-6" />
        </button>
        <div className="flex items-center gap-2">
          <div className="h-7 w-7 rounded-lg bg-gradient-to-br from-indigo-500 to-violet-600 flex items-center justify-center">
            <GraduationCap className="h-4 w-4 text-white" />
          </div>
          <span className="text-sm font-bold text-gray-900">LearnSphere</span>
        </div>
        <div className="w-8" />
      </header>

      {/* ─── Mobile drawer + backdrop ─────────────────────────── */}
      {drawerOpen && (
        <div
          className="fixed inset-0 z-40 bg-slate-900/50 backdrop-blur-sm lg:hidden"
          onClick={() => setDrawerOpen(false)}
          aria-hidden="true"
        />
      )}
      <aside
        className={cn(
          'flex flex-col bg-white shrink-0 z-50',
          // Desktop sidebar
          'lg:w-64 lg:relative lg:border-r lg:border-gray-200 lg:translate-x-0',
          // Mobile off-canvas drawer
          'fixed top-0 left-0 h-full w-72 max-w-[85vw] border-r border-gray-200',
          'transition-transform duration-300 ease-in-out',
          drawerOpen ? 'translate-x-0' : '-translate-x-full'
        )}
      >
        <div className="flex items-center justify-between lg:block">
          {brand}
          <button
            onClick={() => setDrawerOpen(false)}
            className="lg:hidden p-2 mr-2 rounded-lg text-gray-500 hover:bg-gray-100 transition-colors"
            aria-label="Close menu"
          >
            <X className="h-5 w-5" />
          </button>
        </div>
        {nav(() => setDrawerOpen(false))}
      </aside>

      {/* ─── Main Content ────────────────────────────────────── */}
      <main className="flex-1 overflow-y-auto lg:ml-0">
        <div className="mx-auto max-w-7xl p-4 sm:p-6 lg:p-8">{children || <Outlet />}</div>
      </main>
    </div>
  );
}