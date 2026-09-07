import { useEffect, useState, useCallback } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import {
  GraduationCap,
  LogOut,
  Menu,
  X,
  ChevronDown,
  PanelLeft,
  UserCircle2,
} from 'lucide-react';

import { cn } from '../../lib/utils';
import { assetUrl } from '../../lib/assets';
import { useAuth } from '../../hooks/useAuth';
import api from '../../lib/axios';

/* -------------------------------------------------------------------------- */
/* Design Tokens                                                              */
/* -------------------------------------------------------------------------- */

const SIDEBAR_EXPANDED = 252;
const SIDEBAR_COLLAPSED = 76;
const NAV_ITEM_HEIGHT = 40;
const ICON_SIZE = 24;

const PROJECT_COLOR = {
  activeBg: 'bg-indigo-50',
  activeText: 'text-indigo-700',
  hoverBg: 'hover:bg-indigo-50',
  hoverText: 'hover:text-indigo-700',
  indicator: 'bg-indigo-600',
};

/**
 * Shared application layout (Admin / Instructor / Student).
 *
 * Desktop:
 * - Left sidebar with LearnStreak branding. Collapsed (icon-only) by default,
 *   showing just the logo; hovering the sidebar expands it to reveal the
 *   navigation labels. A footer toggle pins it open/closed.
 * - Hover-expanded / pinned-expanded: icon + full label rows.
 * - Professional top navbar with a profile dropdown (photo, name, email,
 *   role / department / academic year); the LearnStreak brand mark lives in
 *   the sidebar header.
 *
 * Mobile:
 * - Full navigation drawer reusing the same nav items.
 *
 * Business logic, auth, routing and profile handling are preserved.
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
  /* Icon-only by default; expands on hover (and via the footer pin toggle). */
  const [collapsed, setCollapsed] = useState(true);
  const [hoverExpanded, setHoverExpanded] = useState(false);
  const [profileMenuOpen, setProfileMenuOpen] = useState(false);
  const [tooltip, setTooltip] = useState(null);

  const expanded = hoverExpanded || !collapsed;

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

  useEffect(() => {
    setAvatarError(false);
  }, [profile?.avatarUrl]);

  /* ------------------------------------------------------------------------ */
  /* Navigation closures                                                      */
  /* ------------------------------------------------------------------------ */

  useEffect(() => {
    setDrawerOpen(false);
    setProfileMenuOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    document.body.style.overflow = drawerOpen ? 'hidden' : '';
    return () => {
      document.body.style.overflow = '';
    };
  }, [drawerOpen]);

  /* ------------------------------------------------------------------------ */
  /* Helpers                                                                  */
  /* ------------------------------------------------------------------------ */

  const isActive = useCallback(
    (path) =>
      location.pathname === path || location.pathname.startsWith(`${path}/`),
    [location.pathname]
  );

  const displayName =
    profile?.fullName || authUser?.fullName || role;

  const email = profile?.email || authUser?.email || '';

  /* Title-cased human role (handles uppercase labels like "STUDENT") */
  const roleTitle =
    roleLabel === roleLabel?.toUpperCase()
      ? roleLabel.charAt(0) + roleLabel.slice(1).toLowerCase()
      : roleLabel || role;

  /* Sidebar profile subtitle — role-specific metadata */
  const profileMeta = useCallback(() => {
    if (role === 'Student') {
      const parts = [];
      if (profile?.department) parts.push(profile.department);
      if (profile?.year) parts.push(`Year ${profile.year}`);
      if (profile?.semester) parts.push(`Sem ${profile.semester}`);
      return parts.length > 0 ? parts.join(' · ') : roleTitle;
    }
    const parts = [];
    if (profile?.department) parts.push(profile.department);
    if (profile?.designation) parts.push(profile.designation);
    return parts.length > 0 ? parts.join(' · ') : roleTitle;
  }, [role, roleTitle, profile]);

  /* ------------------------------------------------------------------------ */
  /* Shared pieces                                                            */
  /* ------------------------------------------------------------------------ */

  function Avatar({ size = 'md', showRing = true }) {
    const dims =
      size === 'sm'
        ? 'h-9 w-9 text-sm'
        : size === 'lg'
          ? 'h-10 w-10 text-[15px]'
          : 'h-10 w-10 text-[15px]';

    if (profile?.avatarUrl && !avatarError) {
      return (
        <img
          src={assetUrl(profile.avatarUrl)}
          alt=""
          onError={() => setAvatarError(true)}
          className={cn(
            'shrink-0 rounded-full object-cover',
            dims,
            showRing && 'ring-2 ring-white'
          )}
        />
      );
    }

    return (
      <div
        className={cn(
          'flex shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-indigo-500 to-violet-600 font-bold text-white',
          dims,
          showRing && 'ring-2 ring-white'
        )}
      >
        {displayName?.charAt(0)?.toUpperCase()}
      </div>
    );
  }

  function LogoMark({ size = 'md' }) {
    const box =
      size === 'lg' ? 'h-12 w-12 rounded-xl' : 'h-9 w-9 rounded-lg';
    const icon = size === 'lg' ? 'h-7 w-7' : 'h-5 w-5';

    return (
      <div
        className={cn(
          'flex shrink-0 items-center justify-center bg-gradient-to-br from-indigo-500 to-violet-600 shadow-md shadow-indigo-500/20',
          box
        )}
      >
        <GraduationCap
          className={cn('text-white', icon)}
          strokeWidth={2}
        />
      </div>
    );
  }

  function Logo({ size = 'md' }) {
    return (
      <div className="flex min-w-0 items-center gap-3">
        <LogoMark size={size} />
        <span
          className={cn(
            'truncate font-extrabold tracking-tight text-slate-900',
            size === 'lg' ? 'text-xl' : 'text-lg'
          )}
        >
          LearnStreak
        </span>
      </div>
    );
  }

  /* ------------------------------------------------------------------------ */
  /* Mobile navigation                                                         */
  /* ------------------------------------------------------------------------ */

  const MobileNavItem = ({ item }) => {
    const active = isActive(item.path);
    return (
      <Link
        to={item.path}
        onClick={() => setDrawerOpen(false)}
        aria-current={active ? 'page' : undefined}
        className={cn(
          'relative flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-[13px] font-medium transition-all duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/30',
          active
            ? 'bg-indigo-50 text-indigo-700'
            : ['text-slate-500', 'hover:bg-slate-50', 'hover:text-slate-900']
        )}
      >
        <span
          aria-hidden="true"
          className={cn(
            'absolute left-0 top-1/2 h-5 w-[3px] -translate-y-1/2 rounded-r-full bg-indigo-600',
            active ? 'opacity-100' : 'opacity-0'
          )}
        />
        <item.icon
          aria-hidden="true"
          className={cn('h-5 w-5 shrink-0', active ? 'text-indigo-600' : 'text-slate-400')}
          strokeWidth={active ? 2.2 : 1.8}
        />
        <span className="truncate">{item.label}</span>
      </Link>
    );
  };

  /* ------------------------------------------------------------------------ */
  /* Desktop navigation                                                        */
  /* ------------------------------------------------------------------------ */

  const DesktopNavItem = ({ item }) => {
    const active = isActive(item.path);

    const handleTooltipEnter = (e) => {
      if (!expanded) {
        const rect = e.currentTarget.getBoundingClientRect();
        const tooltipWidth = 80;
        let x = rect.right + 10;
        if (x + tooltipWidth > window.innerWidth - 8) {
          x = rect.left - tooltipWidth - 10;
        }
        setTooltip({ x, y: rect.top + rect.height / 2, label: item.label });
      }
    };

    const handleTooltipLeave = () => {
      setTooltip(null);
    };

    return (
      <Link
        to={item.path}
        aria-label={item.label}
        aria-current={active ? 'page' : undefined}
        className={cn(
          'group relative flex items-center rounded-xl transition-all duration-200 ease-out focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/40 focus-visible:ring-offset-1',
          expanded ? 'gap-3 pl-4 pr-3 mx-3' : 'justify-center px-2',
          active
            ? [PROJECT_COLOR.activeBg, PROJECT_COLOR.activeText, 'shadow-sm shadow-indigo-500/5']
            : ['text-slate-500', PROJECT_COLOR.hoverBg, PROJECT_COLOR.hoverText]
        )}
        style={{ height: NAV_ITEM_HEIGHT }}
        onMouseEnter={handleTooltipEnter}
        onMouseLeave={handleTooltipLeave}
      >
        <span
          aria-hidden="true"
          className={cn(
            'absolute top-1/2 h-7 w-[3px] -translate-y-1/2 rounded-full',
            PROJECT_COLOR.indicator,
            'transition-all duration-200',
            active ? 'opacity-100' : 'opacity-0',
            expanded ? 'left-1' : 'left-0'
          )}
        />
        <item.icon
          aria-hidden="true"
          className={cn(
            'h-6 w-6 shrink-0 transition-all duration-200',
            active ? 'text-indigo-600' : 'text-slate-400 group-hover:text-indigo-600'
          )}
          style={{ width: ICON_SIZE, height: ICON_SIZE }}
          strokeWidth={active ? 2.2 : 1.9}
        />
        {expanded && (
          <span
            className={cn(
              'animate-fadeIn truncate text-[13px] font-medium leading-none',
              active ? 'text-indigo-700' : 'text-slate-600 group-hover:text-indigo-700'
            )}
          >
            {item.label}
          </span>
        )}
      </Link>
    );
  };

  const renderDesktopNavigation = () => (
    <nav
      aria-label={`${roleLabel || role} navigation`}
      className="flex-1 overflow-y-auto overflow-x-hidden pb-4 pt-4"
    >
      <div className='flex flex-col gap-1'>
        {navItems.map((item, idx) => (
          <div key={`nav-${item.path}-${idx}`}>
            <DesktopNavItem item={item} />
            {item.children && expanded && item.children.map((child, ci) => (
              <div key={`nav-child-${child.path}-${ci}`} className="ml-5">
                <DesktopNavItem item={child} />
              </div>
            ))}
          </div>
        ))}
      </div>
    </nav>
  );

  /* ------------------------------------------------------------------------ */
  /* Navbar                                                                    */
  /* ------------------------------------------------------------------------ */

  function Navbar() {
    return (
      <header className="z-30 shrink-0 border-b border-slate-200 bg-white">
        <div className="flex h-16 items-center justify-between gap-4 px-4 sm:px-6">
          <div className="flex shrink-0 items-center gap-3">
            <button
              type="button"
              onClick={() => setDrawerOpen(true)}
              className="rounded-lg p-2 text-slate-600 transition-colors hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/30 lg:hidden"
              aria-label="Open menu"
            >
              <Menu className="h-5 w-5" />
            </button>

            {/* Brand — mobile only (sidebar handles branding on desktop) */}
            <div className="flex items-center gap-2.5 lg:hidden">
              <LogoMark size="sm" />
              <span className="text-lg font-extrabold tracking-tight text-slate-900">
                LearnStreak
              </span>
            </div>
          </div>

          {/* Profile dropdown */}
          <div className="relative ml-auto flex shrink-0 items-center">
            <button
              type="button"
              onClick={() => setProfileMenuOpen((v) => !v)}
              className={cn(
                'flex items-center gap-3 rounded-xl border border-slate-200 py-1.5 pl-1.5 pr-2.5 transition-colors hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/30',
                profileMenuOpen && 'bg-slate-50'
              )}
              aria-haspopup="menu"
              aria-expanded={profileMenuOpen}
              aria-label="User profile menu"
            >
              <Avatar size="sm" />
              <span className="hidden min-w-0 text-left sm:block">
                <span className="block max-w-[180px] truncate text-sm font-semibold text-slate-900">
                  {displayName}
                </span>
                <span className="block max-w-[180px] truncate text-[11px] text-slate-500">
                  {roleTitle}
                </span>
              </span>
              <ChevronDown
                className={cn(
                  'h-4 w-4 text-slate-400 transition-transform',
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
                    <Avatar size="md" />
                    <div className="min-w-0 flex-1">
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

  /* ------------------------------------------------------------------------ */
  /* Desktop sidebar                                                           */
  /* ------------------------------------------------------------------------ */

  function Sidebar() {
    return (
      <aside
        onMouseEnter={() => setHoverExpanded(true)}
        onMouseLeave={() => setHoverExpanded(false)}
        className="hidden h-full shrink-0 flex-col border-r border-slate-200 bg-white transition-[width] duration-300 ease-in-out lg:flex"
        style={{ width: expanded ? SIDEBAR_EXPANDED : SIDEBAR_COLLAPSED }}
        aria-expanded={expanded}
      >
        {/* Logo header */}
        <div
          className={cn(
            'flex h-[72px] shrink-0 items-center border-b border-slate-100',
            expanded ? 'px-5' : 'justify-center'
          )}
        >
          {expanded ? <Logo size="lg" /> : <LogoMark size="lg" />}
        </div>

        {renderDesktopNavigation()}

        {/* Tooltip for collapsed sidebar nav items */}
        {tooltip && (
          <div
            className="fixed z-[60] rounded-lg bg-gray-900 px-2.5 py-1.5 text-xs font-medium text-white shadow-lg pointer-events-none whitespace-nowrap"
            style={{
              left: `${tooltip.x}px`,
              top: `${tooltip.y}px`,
              transform: 'translateY(-50%)',
            }}
          >
            {tooltip.label}
          </div>
        )}

        {/* Profile + logout */}
        <div className="shrink-0 border-t border-slate-100 p-3">
          <Link
            to={profilePath}
            className={cn(
              'mb-2 flex items-center rounded-xl transition-colors',
              expanded ? 'gap-3 px-3 py-2.5' : 'justify-center py-2',
              isActive(profilePath) ? 'bg-indigo-50' : 'hover:bg-slate-50'
            )}
          >
            <Avatar size="sm" showRing={false} />
            {expanded && (
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-semibold text-slate-900">
                  {displayName}
                </p>
                <p className="truncate text-[11px] text-slate-500">
                  {profileMeta()}
                </p>
              </div>
            )}
          </Link>

          <button
            type="button"
            onClick={onLogout}
            className={cn(
              'flex w-full items-center rounded-xl text-sm font-medium text-slate-500 transition-colors hover:bg-red-50 hover:text-red-600',
              expanded ? 'gap-3 px-3 py-2.5' : 'justify-center py-2'
            )}
          >
            <LogOut className="h-5 w-5 text-slate-400" strokeWidth={1.9} />
            {expanded && <span>Logout</span>}
          </button>
        </div>

        {/* Pin toggle (expanded on hover, or pinned via this control) */}
        <div className="shrink-0 border-t border-slate-100 p-2">
          <button
            type="button"
            onClick={() => {
              setHoverExpanded(false);
              setCollapsed((value) => !value);
            }}
            className={cn(
              'flex items-center rounded-lg text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/30',
              expanded ? 'w-full gap-2 px-2 py-1.5 text-xs font-medium' : 'w-full justify-center py-2'
            )}
            aria-label={expanded ? 'Collapse sidebar' : 'Expand sidebar'}
            title={expanded ? 'Collapse sidebar' : 'Expand sidebar'}
          >
            <PanelLeft className={cn('h-4 w-4', expanded && 'rotate-180')} />
            {expanded && <span>Collapse</span>}
          </button>
        </div>
      </aside>
    );
  }

  /* ------------------------------------------------------------------------ */
  /* Mobile drawer                                                             */
  /* ------------------------------------------------------------------------ */

  function MobileDrawer() {
    return (
      <>
        <aside
          className={cn(
            'fixed left-0 top-0 z-50 flex h-full w-72 max-w-[85vw] flex-col border-r border-slate-200 bg-white shadow-2xl shadow-black/10 transition-transform duration-300 ease-in-out lg:hidden',
            drawerOpen ? 'translate-x-0' : '-translate-x-full'
          )}
        >
          <div className="flex h-16 shrink-0 items-center justify-between border-b border-slate-100 px-5">
            <Logo size="md" />
            <button
              type="button"
              onClick={() => setDrawerOpen(false)}
              className="rounded-lg p-2 text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500/30"
              aria-label="Close menu"
            >
              <X className="h-5 w-5" />
            </button>
          </div>

          <div className="border-b border-slate-100 px-4 py-3.5">
            <div className="flex items-center gap-3">
              <Avatar size="md" />
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-semibold text-slate-900">
                  {displayName}
                </p>
                <span className="truncate text-[10px] font-bold uppercase tracking-wider text-indigo-600/80">
                  {roleTitle}
                </span>
              </div>
            </div>
            {profileMeta() !== (roleLabel || role) && (
              <p className="mt-1.5 truncate text-xs text-slate-500">
                {profile?.department}
                {role === 'Student' && profile?.year
                  ? ` · Year ${profile.year}`
                  : ''}
              </p>
            )}
          </div>

          <nav
            aria-label={`${roleLabel || role} navigation`}
            className="flex-1 space-y-0.5 overflow-y-auto px-3 py-3"
          >
            {navItems.map((item, idx) => (
              <div key={`mob-nav-${item.path}-${idx}`}>
                <MobileNavItem item={item} />
                {item.children && item.children.map((child, ci) => (
                  <div key={`mob-nav-child-${child.path}-${ci}`} className="ml-5">
                    <MobileNavItem item={child} />
                  </div>
                ))}
              </div>
            ))}
          </nav>

          <div className="shrink-0 space-y-0.5 border-t border-slate-100 px-3 pb-3 pt-3">
            <Link
              to={profilePath}
              onClick={() => setDrawerOpen(false)}
              aria-current={isActive(profilePath) ? 'page' : undefined}
              className={cn(
                'relative flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-[13px] font-medium transition-all duration-200',
                isActive(profilePath)
                  ? 'bg-indigo-50 text-indigo-700'
                  : ['text-slate-500', 'hover:bg-slate-50', 'hover:text-slate-900']
              )}
            >
              <span
                aria-hidden="true"
                className={cn(
                  'absolute left-0 top-1/2 h-5 w-[3px] -translate-y-1/2 rounded-r-full bg-indigo-600',
                  isActive(profilePath) ? 'opacity-100' : 'opacity-0'
                )}
              />
              <UserCircle2 className="h-5 w-5 shrink-0 text-slate-400" strokeWidth={1.8} />
              <span>Profile</span>
            </Link>

            <button
              type="button"
              onClick={onLogout}
              className="flex w-full items-center gap-3 rounded-xl px-3.5 py-2.5 text-[13px] font-medium text-red-500 transition-all duration-200 hover:bg-red-50 hover:text-red-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-red-500/30"
            >
              <LogOut className="h-5 w-5 shrink-0" strokeWidth={1.8} />
              <span>Logout</span>
            </button>
          </div>
        </aside>
      </>
    );
  }

  /* ------------------------------------------------------------------------ */
  /* Render                                                                    */
  /* ------------------------------------------------------------------------ */

  return (
    <div className="flex h-dvh bg-slate-50">
      {/* Sidebar spans full viewport height on the left */}
      <Sidebar />

      {/* Main column: navbar + content, to the right of the sidebar */}
      <div className="flex min-w-0 flex-1 flex-col">
        <Navbar />
        <main className="min-w-0 flex-1 overflow-y-auto">
          <div className="p-4 sm:p-5 lg:p-6">
            {children || <Outlet />}
          </div>
        </main>
      </div>

      {drawerOpen && (
        <div
          className="fixed inset-0 z-40 bg-slate-900/50 backdrop-blur-sm lg:hidden"
          onClick={() => setDrawerOpen(false)}
          aria-hidden="true"
        />
      )}

      <MobileDrawer />
    </div>
  );
}
