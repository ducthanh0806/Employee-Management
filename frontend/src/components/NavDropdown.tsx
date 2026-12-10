import { useEffect, useMemo, useRef, useState } from 'react';
import { NavLink, useLocation } from 'react-router-dom';
import { useLanguage } from '../context/LanguageContext';
import type { Role } from '../types/auth';

interface NavDropdownProps {
  role: Role;
}

interface NavItem {
  to: string;
  label: string;
}

interface NavGroup {
  label: string;
  items: NavItem[];
}

/**
 * Dropdown navigation menu displaying role-filtered application routes.
 */
export function NavDropdown({ role }: NavDropdownProps) {
  const { t } = useLanguage();
  const [open, setOpen] = useState(false);
  const dropdownRef = useRef<HTMLDivElement>(null);
  const location = useLocation();

  const groups = useMemo<NavGroup[]>(() => {
    const isAdmin = role === 'ADMIN';
    const canManageEmployees = isAdmin || role === 'MANAGER';
    const result: NavGroup[] = [];

    if (canManageEmployees) {
      result.push({
        label: t('nav.group.management'),
        items: [
          { to: '/dashboard', label: t('nav.dashboard') },
          { to: '/employees', label: t('nav.employees') },
          { to: '/departments', label: t('nav.departments') },
          { to: '/positions', label: t('nav.positions') },
          { to: '/attendance-management', label: t('nav.attendanceManagement') },
          { to: '/leave-management', label: t('nav.leaveManagement') },
        ],
      });
    }

    if (isAdmin) {
      result.push({
        label: t('nav.group.payrollHoliday'),
        items: [
          { to: '/payroll-management', label: t('nav.payrollManagement') },
          { to: '/holidays', label: t('nav.holidays') },
        ],
      });
    }

    if (!isAdmin) {
      const personalItems: NavItem[] = canManageEmployees
        ? [{ to: '/attendance', label: t('nav.myAttendance') }]
        : [
            { to: '/dashboard', label: t('nav.dashboard') },
            { to: '/attendance', label: t('nav.myAttendance') },
          ];
      personalItems.push(
        { to: '/my-leave', label: t('nav.myLeave') },
        { to: '/my-payroll', label: t('nav.myPayroll') },
        { to: '/my-profile', label: t('nav.myProfile') },
      );

      result.push({
        label: t('nav.group.personal'),
        items: personalItems,
      });
    }

    return result;
  }, [role, t]);

  const activeLabel = useMemo(() => {
    for (const group of groups) {
      const match = group.items.find(
        (item) =>
          location.pathname === item.to || location.pathname.startsWith(`${item.to}/`),
      );
      if (match) {
        return match.label;
      }
    }
    return t('nav.menuLabel');
  }, [groups, location.pathname, t]);

  useEffect(() => {
    setOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    if (!open) {
      return;
    }

    const handleMouseDown = (event: MouseEvent) => {
      if (!dropdownRef.current?.contains(event.target as Node)) {
        setOpen(false);
      }
    };

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
      }
    };

    document.addEventListener('mousedown', handleMouseDown);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleMouseDown);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  return (
    <div className="nav-dropdown" ref={dropdownRef}>
      <button
        type="button"
        className={`nav-dropdown-trigger${open ? ' open' : ''}`}
        onClick={() => setOpen((prev) => !prev)}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls="main-nav-dropdown"
      >
        <svg
          width="16"
          height="16"
          viewBox="0 0 16 16"
          fill="none"
          aria-hidden="true"
        >
          <path
            d="M2.5 4h11M2.5 8h11M2.5 12h11"
            stroke="currentColor"
            strokeWidth="1.6"
            strokeLinecap="round"
          />
        </svg>
        <span className="nav-dropdown-label">{activeLabel}</span>
        <svg
          className="nav-dropdown-chevron"
          width="14"
          height="14"
          viewBox="0 0 16 16"
          fill="none"
          aria-hidden="true"
        >
          <path
            d="M4 6l4 4 4-4"
            stroke="currentColor"
            strokeWidth="1.6"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
      </button>

      {open && (
        <div id="main-nav-dropdown" className="nav-dropdown-menu" role="menu">
          {groups.map((group) => (
            <div key={group.label} className="nav-dropdown-group">
              {groups.length > 1 && (
                <div className="nav-dropdown-group-label">{group.label}</div>
              )}
              {group.items.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  role="menuitem"
                  onClick={() => setOpen(false)}
                  className={({ isActive }) =>
                    `nav-dropdown-item${isActive ? ' active' : ''}`
                  }
                >
                  {item.label}
                </NavLink>
              ))}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
