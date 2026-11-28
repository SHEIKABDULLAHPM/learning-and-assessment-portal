import { useEffect, useEffectEvent, useState, useCallback, useMemo } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import {
  LogOut,
  Menu,
  X,
  ChevronDown,
  UserCircle2,
} from 'lucide-react';

import { LayoutContext } from './LayoutContext';
import NotificationBell from './NotificationBell';

import { cn } from '../../lib/utils';
import { assetUrl } from '../../lib/assets';
import { useAuth } from '../../hooks/useAuth';
import api from '../../lib/axios';
import portalLogo from '../../assets/portal-logo.png';

/* -------------------------------------------------------------------------- */
/* Cognitive Head Logo (PCDP Portal Brand)                                    */
/* -------------------------------------------------------------------------- */

function CognitiveHeadLogo({ className = 'h-9 w-9' }) {
  return (
    <img
      src={portalLogo}
      alt="PCDP Portal Logo"
      className={cn('object-contain shrink-0', className)}
    />
  );
}

/* -------------------------------------------------------------------------- */
/* Profile Avatar (Rounded-Square card matching reference)                    */
/*                                                                            */
/* Top-level on purpose: components declared inside another component are     */
/* recreated on every render and lose their state (react-hooks/static-        */
/* components), so every value they need arrives as an explicit prop.         */
/* -------------------------------------------------------------------------- */

function Avatar({ profile, avatarError, displayName, onError, size = 'md' }) {
  const dims = size === 'sm' ? 'h-8 w-8 text-xs' : 'h-10 w-10 text-sm';

  if (profile?.avatarUrl && !avatarError) {
    return (
      <img
        src={assetUrl(profile.avatarUrl)}
        alt={displayName || 'User'}
        onError={onError}
        className={cn(
          'shrink-0 rounded-lg object-cover border border-slate-200',
          dims
        )}
      />
    );
  }

  return (
    <div
      className={cn(
        'flex shrink-0 items-center justify-center rounded-lg bg-gradient-to-br from-indigo-500 to-violet-600 font-bold text-white border border-slate-200 shadow-sm',
        dims
      )}
    >
      {displayName?.charAt(0)?.toUpperCase() || 'U'}
    </div>
  );
}

/* -------------------------------------------------------------------------- */
/* Top Navbar                                                                 */
/* -------------------------------------------------------------------------- */

function Navbar({
  isLearnPage,
  headerExtra,
  profileMenuOpen,
  setProfileMenuOpen,
  setDrawerOpen,
  profile,
  avatarError,
  setAvatarError,
  displayName,
  rollNumber,
  email,
  roleTitle,
  role,
  profilePath,
  onLogout,
}) {
  const avatarProps = {
    profile,
    avatarError,
    displayName,
    onError: () => setAvatarError(true),
  };
  return (
    <header className="z-30 shrink-0 border-b border-slate-100 bg-white">
      <div className="flex h-16 items-center justify-between gap-4 px-4 sm:px-6">
        <div className="flex min-w-0 flex-1 items-center gap-3">
          <button
            type="button"
            onClick={() => setDrawerOpen(true)}
            className={cn(
              'rounded-lg p-2 text-slate-600 transition-colors hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/30',
              isLearnPage ? 'hidden' : 'lg:hidden'
            )}
            aria-label="Open menu"
          >
            <Menu className="h-5 w-5" />
          </button>

          {/* Portal Title & Branding */}
          <div className="flex items-center gap-3">
            <div className="lg:hidden">
              <CognitiveHeadLogo className="h-8 w-8" />
            </div>
            <span className="font-bold text-lg text-slate-800 tracking-tight">
              SkillStreak
            </span>
          </div>

          {/* Dynamic header content (fills space e.g. for player on learn page) */}
          {headerExtra}
        </div>

        {/* User Profile Section on the Right */}
        <div className="relative ml-auto flex shrink-0 items-center">
          <NotificationBell />
          <button
            type="button"
            onClick={() => setProfileMenuOpen((v) => !v)}
            className={cn(
              'flex items-center gap-3 rounded-xl p-1 transition-colors hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/30',
              profileMenuOpen && 'bg-slate-50'
            )}
            aria-haspopup="menu"
            aria-expanded={profileMenuOpen}
            aria-label="User profile menu"
          >
            <Avatar size="md" {...avatarProps} />
            <div className="hidden min-w-0 text-left sm:block">
              {rollNumber && (
                <span className="block text-[11px] font-semibold text-slate-500 uppercase tracking-wider leading-tight">
                  {rollNumber}
                </span>
              )}
              <span className="block max-w-[200px] truncate text-sm font-bold text-slate-800 tracking-tight leading-tight">
                {displayName?.toUpperCase()}
              </span>
            </div>
            <ChevronDown
              className={cn(
                'h-4 w-4 text-slate-400 transition-transform ml-0.5',
                profileMenuOpen && 'rotate-180'
              )}
            />
          </button>

          {profileMenuOpen && (
            <>
              <div
                className="fixed inset-0 z-40"
                onClick={() => setProfileMenuOpen(false)}
                aria-hidden="true"
              />
              <div
                role="menu"
                className="absolute right-0 top-[calc(100%+8px)] z-50 w-72 overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-xl shadow-slate-900/10"
              >
                <div className="flex items-center gap-3 border-b border-slate-100 px-4 py-3.5">
                  <Avatar size="md" {...avatarProps} />
                  <div className="min-w-0 flex-1">
                    {rollNumber && (
                      <p className="text-xs font-semibold text-indigo-600 uppercase tracking-wider">
                        {rollNumber}
                      </p>
                    )}
                    <p className="truncate text-sm font-bold text-slate-900">
                      {displayName}
                    </p>
                    <p className="truncate text-xs text-slate-500">
                      {email}
                    </p>
                  </div>
                </div>

                <div className="space-y-1.5 px-4 py-3 text-sm">
                  <div className="flex items-center justify-between gap-3">
                    <span className="text-slate-500">Role</span>
                    <span className="font-medium capitalize text-slate-900">
                      {roleTitle}
                    </span>
                  </div>
                  {profile?.department && (
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-slate-500">Department</span>
                      <span className="truncate font-medium text-slate-900">
                        {profile.department}
                      </span>
                    </div>
                  )}
                  {role === 'Student' && profile?.year && (
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-slate-500">Academic Year</span>
                      <span className="truncate font-medium text-slate-900">
                        {profile.year}
                        {profile.semester ? ` · Sem ${profile.semester}` : ''}
                      </span>
                    </div>
                  )}
                  {role !== 'Student' && profile?.designation && (
                    <div className="flex items-center justify-between gap-3">
                      <span className="text-slate-500">Designation</span>
                      <span className="truncate font-medium text-slate-900">
                        {profile.designation}
                      </span>
                    </div>
                  )}
                </div>

                <div className="border-t border-slate-100 p-1.5">
                  <Link
                    to={profilePath}
                    onClick={() => setProfileMenuOpen(false)}
                    className="flex items-center gap-2.5 rounded-lg px-3 py-2 text-sm font-medium text-slate-600 transition-colors hover:bg-slate-100 hover:text-slate-900"
                  >
                    <UserCircle2 className="h-4 w-4 text-slate-400" />
                    View Profile
                  </Link>
                  <button
                    type="button"
                    onClick={() => {
                      setProfileMenuOpen(false);
                      onLogout();
                    }}
                    className="flex w-full items-center gap-2.5 rounded-lg px-3 py-2 text-sm font-medium text-red-500 transition-colors hover:bg-red-50 hover:text-red-600"
                  >
                    <LogOut className="h-4 w-4" />
                    Logout
                  </button>
                </div>
              </div>
            </>
          )}
        </div>
      </div>
    </header>
  );
}

/* -------------------------------------------------------------------------- */
/* Desktop Sidebar (Slim icon column with signature floating active pill)     */
/* -------------------------------------------------------------------------- */

function Sidebar({ roleLabel, role, navItems, isActive, onLogout }) {
  return (
    <aside
      className="hidden h-full shrink-0 flex-col border-r border-slate-100 bg-white lg:flex w-[72px] relative z-50 overflow-visible select-none"
      aria-label={`${roleLabel || role} navigation`}
    >
      {/* Logo Header */}
      <div className="flex h-16 shrink-0 items-center justify-center border-b border-slate-100">
        <CognitiveHeadLogo className="h-9 w-9" />
      </div>

      {/* Center Nav Items */}
      <nav className="flex-1 py-4 flex flex-col items-center gap-2 overflow-visible w-full">
        {navItems.map((item, idx) => {
          const active = isActive(item.path);

          return (
            <div
              key={`nav-${item.path}-${idx}`}
              className="relative flex items-center justify-center w-full"
            >
              <Link
                to={item.path}
                aria-label={item.label}
                aria-current={active ? 'page' : undefined}
                className={cn(
                  'group relative flex h-11 w-11 items-center justify-center rounded-xl transition-colors duration-150 select-none',
                  active
                    ? 'bg-[#7c3aed] text-white shadow-sm hover:bg-[#6d28d9]'
                    : 'text-slate-400 hover:bg-[#7c3aed] hover:text-white hover:shadow-md hover:shadow-purple-500/20'
                )}
              >
                <item.icon
                  className="h-5 w-5 shrink-0"
                  strokeWidth={active ? 2.2 : 1.9}
                />

                {/* Clean purple tooltip label on hover */}
                <div className="pointer-events-none absolute left-[calc(100%+10px)] top-1/2 -translate-y-1/2 hidden group-hover:flex items-center z-50">
                  <div className="relative rounded-lg bg-[#7c3aed] px-3 py-1.5 text-xs font-semibold text-white shadow-lg shadow-purple-500/25 whitespace-nowrap">
                    {item.label}
                    <span className="absolute -left-1 top-1/2 -translate-y-1/2 border-y-4 border-y-transparent border-r-4 border-r-[#7c3aed]" />
                  </div>
                </div>
              </Link>
            </div>
          );
        })}
      </nav>

      {/* Bottom Logout Button */}
      <div className="shrink-0 p-3 border-t border-slate-100 w-full flex items-center justify-center">
        <button
          type="button"
          onClick={onLogout}
          aria-label="Logout"
          className="group relative flex h-11 w-11 items-center justify-center rounded-xl text-slate-400 transition-colors duration-150 hover:bg-red-500 hover:text-white hover:shadow-md hover:shadow-red-500/20"
        >
          <LogOut className="h-5 w-5 shrink-0" strokeWidth={1.9} />

          {/* Clean tooltip on hover */}
          <div className="pointer-events-none absolute left-[calc(100%+10px)] top-1/2 -translate-y-1/2 hidden group-hover:flex items-center z-50">
            <div className="relative rounded-lg bg-red-600 px-3 py-1.5 text-xs font-semibold text-white shadow-lg shadow-red-500/20 whitespace-nowrap">
              Logout
              <span className="absolute -left-1 top-1/2 -translate-y-1/2 border-y-4 border-y-transparent border-r-4 border-r-red-600" />
            </div>
          </div>
        </button>
      </div>
    </aside>
  );
}

/* -------------------------------------------------------------------------- */
/* Mobile Drawer                                                              */
/* -------------------------------------------------------------------------- */

function MobileDrawer({
  drawerOpen,
  setDrawerOpen,
  navItems,
  isActive,
  profile,
  avatarError,
  setAvatarError,
  rollNumber,
  displayName,
  roleTitle,
  roleLabel,
  role,
  profilePath,
  onLogout,
}) {
  return (
    <aside
      className={cn(
        'fixed left-0 top-0 z-50 flex h-full w-72 max-w-[85vw] flex-col border-r border-slate-200 bg-white shadow-2xl shadow-black/10 transition-transform duration-300 ease-in-out lg:hidden',
        drawerOpen ? 'translate-x-0' : '-translate-x-full'
      )}
    >
      <div className="flex h-16 shrink-0 items-center justify-between border-b border-slate-100 px-5">
        <div className="flex items-center gap-3">
          <CognitiveHeadLogo className="h-8 w-8" />
          <span className="font-bold text-lg text-slate-800 tracking-tight">
            SkillStreak
          </span>
        </div>
        <button
          type="button"
          onClick={() => setDrawerOpen(false)}
          className="rounded-lg p-2 text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-600 focus-visible:outline-none"
          aria-label="Close menu"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      <div className="border-b border-slate-100 px-4 py-3.5">
        <div className="flex items-center gap-3">
          <Avatar
            size="md"
            profile={profile}
            avatarError={avatarError}
            displayName={displayName}
            onError={() => setAvatarError(true)}
          />
          <div className="min-w-0 flex-1">
            {rollNumber && (
              <span className="block text-[11px] font-semibold text-indigo-600 uppercase tracking-wider">
                {rollNumber}
              </span>
            )}
            <p className="truncate text-sm font-bold text-slate-900">
              {displayName?.toUpperCase()}
            </p>
            <span className="truncate text-[10px] font-bold uppercase tracking-wider text-slate-400">
              {roleTitle}
            </span>
          </div>
        </div>
      </div>

      <nav
        aria-label={`${roleLabel || role} mobile navigation`}
        className="flex-1 space-y-1 overflow-y-auto px-3 py-3"
      >
        {navItems.map((item, idx) => {
          const active = isActive(item.path);
          return (
            <Link
              key={`mob-nav-${item.path}-${idx}`}
              to={item.path}
              onClick={() => setDrawerOpen(false)}
              aria-current={active ? 'page' : undefined}
              className={cn(
                'flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-[13px] font-medium transition-all duration-200',
                active
                  ? 'bg-[#7c3aed] text-white shadow-sm'
                  : 'text-slate-600 hover:bg-slate-50 hover:text-slate-900'
              )}
            >
              <item.icon
                className={cn('h-5 w-5 shrink-0', active ? 'text-white' : 'text-slate-400')}
                strokeWidth={active ? 2.2 : 1.8}
              />
              <span className="truncate">{item.label}</span>
            </Link>
          );
        })}
      </nav>

      <div className="shrink-0 space-y-0.5 border-t border-slate-100 px-3 pb-3 pt-3">
        <Link
          to={profilePath}
          onClick={() => setDrawerOpen(false)}
          className="flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-[13px] font-medium text-slate-600 hover:bg-slate-50"
        >
          <UserCircle2 className="h-5 w-5 shrink-0 text-slate-400" />
          <span>Profile</span>
        </Link>
        <button
          type="button"
          onClick={onLogout}
          className="flex w-full items-center gap-3 rounded-xl px-3.5 py-2.5 text-[13px] font-medium text-red-500 hover:bg-red-50"
        >
          <LogOut className="h-5 w-5 shrink-0" />
          <span>Logout</span>
        </button>
      </div>
    </aside>
  );
}

/**
 * PCDP Portal Layout (Admin / Instructor / Student)
 * Matches the ps.bitsathy.ac.in PCDP portal reference design:
 * - Slim 72px white sidebar with cognitive head icon at top
 * - Active nav items float as vibrant purple pill buttons extending out to the right
 * - Top navbar with "PCDP Portal" branding and right profile card:
 *   Square avatar photo, student roll number, and uppercase full name
 * - Bottom-right floating purple support button with headphones icon
 * - Zero hardcoding, preserves all auth, routes, and layout features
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
  const [profileMenuOpen, setProfileMenuOpen] = useState(false);
  const [headerExtra, setHeaderExtra] = useState(null);

  const isLearnPage = location.pathname.includes('/learn');

  /* ------------------------------------------------------------------------ */
  /* Profile                                                                  */
  /* ------------------------------------------------------------------------ */

  useEffect(() => {
    let mounted = true;

    api
      .get('/profile/me')
      .then((response) => {
        if (!mounted) return;
        setProfile(response.data);
        setAvatarError(false);
      })
      .catch(() => {
        /* preserve existing behaviour */
      });

    return () => {
      mounted = false;
    };
  }, []);

  // Reset a stale avatar error once the profile photo changes. Routed through an
  // effect event so the effect itself stays free of synchronous setState calls.
  // The photo URL is passed through (and ignored) so the effect re-runs exactly
  // when it changes.
  const clearAvatarError = useEffectEvent(() => {
    setAvatarError(false);
  });
  useEffect(() => {
    clearAvatarError(profile?.avatarUrl);
  }, [profile?.avatarUrl]);

  /* ------------------------------------------------------------------------ */
  /* Navigation closures                                                      */
  /* ------------------------------------------------------------------------ */

  // Close transient UI (drawer, menus, header slot) on navigation. Routed through
  // an effect event so the effect itself stays free of synchronous setState calls.
  // Both values are passed through so the effect re-runs exactly when they change.
  const resetTransientUi = useEffectEvent((learnPage) => {
    setDrawerOpen(false);
    setProfileMenuOpen(false);
    if (!learnPage) {
      setHeaderExtra(null);
    }
  });
  useEffect(() => {
    resetTransientUi(location.pathname, isLearnPage);
  }, [location.pathname, isLearnPage]);

  useEffect(() => {
    document.body.style.overflow = drawerOpen ? 'hidden' : '';
    return () => {
      document.body.style.overflow = '';
    };
  }, [drawerOpen]);

  /* ------------------------------------------------------------------------ */
  /* Helpers                                                                  */
  /* ------------------------------------------------------------------------ */

  /* Every nav path, parents + children, plus the profile path — used to resolve
     the single active item. */
  const navPaths = useMemo(() => {
    const paths = [];
    for (const item of navItems || []) {
      paths.push(item.path);
      if (item.children) {
        for (const child of item.children) paths.push(child.path);
      }
    }
    if (profilePath) paths.push(profilePath);
    return paths;
  }, [navItems, profilePath]);

  /* The active item is the MOST SPECIFIC (longest) path that matches the current
     URL. Without this, sibling items sharing a URL prefix (e.g. "My Assessments"
     `/instructor/assessments` and "Code Reviews" `/instructor/assessments/reviews`)
     would both highlight on the same page. */
  const activePath = useMemo(() => {
    const current = location.pathname;
    let best = null;
    for (const path of navPaths) {
      if (path === current || current.startsWith(`${path}/`)) {
        if (!best || path.length > best.length) best = path;
      }
    }
    return best;
  }, [location.pathname, navPaths]);

  const isActive = useCallback((path) => activePath === path, [activePath]);

  const displayName =
    profile?.fullName || authUser?.fullName || role;

  const email = profile?.email || authUser?.email || '';

  const rollNumber = profile?.rollNumber || authUser?.rollNumber || '';

  /* Title-cased human role */
  const roleTitle =
    roleLabel === roleLabel?.toUpperCase()
      ? roleLabel.charAt(0) + roleLabel.slice(1).toLowerCase()
      : roleLabel || role;

  /* ------------------------------------------------------------------------ */
  /* Main Render                                                              */
  /* ------------------------------------------------------------------------ */

  // During student assessments and level quizzes, completely hide all sidebar
  // and outer layout menus to provide an immersive, distraction-free assessment UI.
  const isStudentQuizPage =
    location.pathname.startsWith('/student') &&
    (location.pathname.includes('/quiz') || location.pathname.includes('/exam'));

  if (isStudentQuizPage) {
    return (
      <LayoutContext.Provider value={{ setHeaderExtra, isLearnPage: false }}>
        <div className="h-screen w-screen max-h-screen bg-[#f8fafc] overflow-hidden flex flex-col">
          {children || <Outlet context={{ setHeaderExtra, isLearnPage: false }} />}
        </div>
      </LayoutContext.Provider>
    );
  }

  return (
    <LayoutContext.Provider value={{ setHeaderExtra, isLearnPage }}>
      <div className="flex h-dvh max-h-dvh bg-[#f8fafc] overflow-hidden relative">
        {/* Left Sidebar */}
        <Sidebar
          roleLabel={roleLabel}
          role={role}
          navItems={navItems}
          isActive={isActive}
          onLogout={onLogout}
        />

        {/* Main Column: Top Navbar + Page Content */}
        <div className="flex min-w-0 flex-1 flex-col min-h-0 overflow-hidden">
          <Navbar
            isLearnPage={isLearnPage}
            headerExtra={headerExtra}
            profileMenuOpen={profileMenuOpen}
            setProfileMenuOpen={setProfileMenuOpen}
            setDrawerOpen={setDrawerOpen}
            profile={profile}
            avatarError={avatarError}
            setAvatarError={setAvatarError}
            displayName={displayName}
            rollNumber={rollNumber}
            email={email}
            roleTitle={roleTitle}
            role={role}
            profilePath={profilePath}
            onLogout={onLogout}
          />
          <main
            className={cn(
              'min-w-0 flex-1 min-h-0',
              isLearnPage ? 'overflow-hidden flex flex-col' : 'overflow-y-auto'
            )}
          >
            <div
              className={cn(
                isLearnPage
                  ? 'h-full w-full flex-1 flex flex-col overflow-hidden min-h-0'
                  : 'p-4 sm:p-5 lg:p-6'
              )}
            >
              {children || <Outlet context={{ setHeaderExtra, isLearnPage }} />}
            </div>
          </main>
        </div>

        {/* Mobile Backdrop */}
        {drawerOpen && (
          <div
            className="fixed inset-0 z-40 bg-slate-900/50 backdrop-blur-sm lg:hidden"
            onClick={() => setDrawerOpen(false)}
            aria-hidden="true"
          />
        )}

        {/* Mobile Drawer */}
        <MobileDrawer
          drawerOpen={drawerOpen}
          setDrawerOpen={setDrawerOpen}
          navItems={navItems}
          isActive={isActive}
          profile={profile}
          avatarError={avatarError}
          setAvatarError={setAvatarError}
          rollNumber={rollNumber}
          displayName={displayName}
          roleTitle={roleTitle}
          roleLabel={roleLabel}
          role={role}
          profilePath={profilePath}
          onLogout={onLogout}
        />
      </div>
    </LayoutContext.Provider>
  );
}
