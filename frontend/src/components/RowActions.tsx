import { useEffect, useRef, useState } from 'react';
import { useLanguage } from '../context/LanguageContext';

export interface RowActionItem {
  key: string;
  label: string;
  onClick: () => void;
  danger?: boolean;
  disabled?: boolean;
  title?: string;
}

export interface RowActionsProps {
  primary?: {
    label: string;
    onClick: () => void;
    variant?: 'secondary' | 'outlined' | 'primary';
    disabled?: boolean;
    title?: string;
    ariaLabel?: string;
  };
  items?: RowActionItem[];
  moreAriaLabel?: string;
}

export function RowActions({ primary, items = [], moreAriaLabel }: RowActionsProps) {
  const { t } = useLanguage();
  const [open, setOpen] = useState(false);
  const [coords, setCoords] = useState<{ top: number; left: number }>({ top: 0, left: 0 });
  const containerRef = useRef<HTMLDivElement | null>(null);
  const triggerRef = useRef<HTMLButtonElement | null>(null);

  useEffect(() => {
    if (!open) return;

    const handleMouseDown = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
      }
    };
    const handleScroll = () => {
      setOpen(false);
    };

    document.addEventListener('mousedown', handleMouseDown);
    document.addEventListener('keydown', handleKeyDown);
    window.addEventListener('scroll', handleScroll, true);
    return () => {
      document.removeEventListener('mousedown', handleMouseDown);
      document.removeEventListener('keydown', handleKeyDown);
      window.removeEventListener('scroll', handleScroll, true);
    };
  }, [open]);

  if (!primary && items.length === 0) {
    return <span>—</span>;
  }

  const toggleMenu = () => {
    if (!open && triggerRef.current) {
      const rect = triggerRef.current.getBoundingClientRect();
      const menuWidth = 188;
      const estimatedHeight = items.length * 36 + 16;
      const spaceBelow = window.innerHeight - rect.bottom;
      const openUp = spaceBelow < estimatedHeight && rect.top > estimatedHeight;
      const top = openUp ? Math.max(8, rect.top - estimatedHeight - 4) : rect.bottom + 4;
      const left = Math.max(8, Math.min(rect.right - menuWidth, window.innerWidth - menuWidth - 8));
      setCoords({ top, left });
    }
    setOpen((prev) => !prev);
  };

  const primaryVariant = primary?.variant ?? 'secondary';
  const safeItems = items.filter((item) => !item.danger);
  const dangerItems = items.filter((item) => item.danger);

  return (
    <div ref={containerRef} className="row-actions">
      {primary && (
        <span
          className={primary.disabled && primary.title ? 'disabled-btn-wrap' : undefined}
          title={primary.title}
        >
          <button
            type="button"
            className={`btn btn-${primaryVariant} btn-sm row-action-primary`}
            disabled={primary.disabled}
            title={primary.title ?? primary.label}
            aria-label={primary.ariaLabel ?? primary.label}
            onClick={primary.onClick}
          >
            {primary.label}
          </button>
        </span>
      )}

      {items.length > 0 && (
        <>
          <button
            ref={triggerRef}
            type="button"
            className="row-action-menu-btn"
            aria-haspopup="menu"
            aria-expanded={open}
            aria-label={moreAriaLabel ?? t('common.moreActions')}
            title={moreAriaLabel ?? t('common.moreActions')}
            onClick={toggleMenu}
          >
            <svg width="15" height="15" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
              <circle cx="5" cy="12" r="2" />
              <circle cx="12" cy="12" r="2" />
              <circle cx="19" cy="12" r="2" />
            </svg>
          </button>

          {open && (
            <div
              className="row-action-dropdown"
              role="menu"
              style={{ top: coords.top, left: coords.left }}
            >
              {safeItems.map((item) => (
                <button
                  key={item.key}
                  type="button"
                  role="menuitem"
                  className="row-action-dropdown-item"
                  disabled={item.disabled}
                  title={item.title ?? item.label}
                  aria-label={item.label}
                  onClick={() => {
                    setOpen(false);
                    item.onClick();
                  }}
                >
                  {item.label}
                </button>
              ))}
              {safeItems.length > 0 && dangerItems.length > 0 && (
                <div className="row-action-divider" role="separator" />
              )}
              {dangerItems.map((item) => (
                <button
                  key={item.key}
                  type="button"
                  role="menuitem"
                  className="row-action-dropdown-item is-danger"
                  disabled={item.disabled}
                  title={item.title ?? item.label}
                  aria-label={item.label}
                  onClick={() => {
                    setOpen(false);
                    item.onClick();
                  }}
                >
                  {item.label}
                </button>
              ))}
            </div>
          )}
        </>
      )}
    </div>
  );
}
