import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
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
  const menuRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!open) return;

    const handleMouseDown = (event: MouseEvent) => {
      const target = event.target as Node;
      const inTrigger = containerRef.current?.contains(target) ?? false;
      const inMenu = menuRef.current?.contains(target) ?? false;
      if (!inTrigger && !inMenu) {
        setOpen(false);
      }
    };

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.stopPropagation();
        setOpen(false);
        triggerRef.current?.focus();
        return;
      }

      if (event.key === 'Tab') {
        setOpen(false);
        return;
      }

      if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
        const menuEl = menuRef.current;
        if (!menuEl) return;
        const buttons = Array.from(
          menuEl.querySelectorAll<HTMLButtonElement>('button[role="menuitem"]:not(:disabled)'),
        );
        if (buttons.length === 0) return;
        event.preventDefault();
        const currentIndex = buttons.indexOf(document.activeElement as HTMLButtonElement);
        const nextIndex =
          event.key === 'ArrowDown'
            ? currentIndex < 0
              ? 0
              : (currentIndex + 1) % buttons.length
            : currentIndex <= 0
              ? buttons.length - 1
              : currentIndex - 1;
        buttons[nextIndex]?.focus();
      }
    };

    const handleScroll = (event: Event) => {
      const target = event.target as Node | null;
      if (menuRef.current && target && menuRef.current.contains(target)) {
        return;
      }
      setOpen(false);
    };

    const handleResize = () => {
      setOpen(false);
    };

    document.addEventListener('mousedown', handleMouseDown);
    document.addEventListener('keydown', handleKeyDown);
    window.addEventListener('scroll', handleScroll, true);
    window.addEventListener('resize', handleResize);
    return () => {
      document.removeEventListener('mousedown', handleMouseDown);
      document.removeEventListener('keydown', handleKeyDown);
      window.removeEventListener('scroll', handleScroll, true);
      window.removeEventListener('resize', handleResize);
    };
  }, [open]);

  if (!primary && items.length === 0) {
    return <span>—</span>;
  }

  const toggleMenu = () => {
    if (!open && triggerRef.current) {
      const rect = triggerRef.current.getBoundingClientRect();
      const menuWidth = 188;
      const hasDivider =
        items.some((item) => !item.danger) && items.some((item) => item.danger);
      const estimatedHeight = items.length * 36 + (hasDivider ? 10 : 0) + 16;
      const spaceBelow = window.innerHeight - rect.bottom;
      const openUp = spaceBelow < estimatedHeight && rect.top > estimatedHeight;
      const top = openUp
        ? Math.max(8, rect.top - estimatedHeight - 4)
        : Math.min(rect.bottom + 4, Math.max(8, window.innerHeight - estimatedHeight - 8));
      const left = Math.max(8, Math.min(rect.right - menuWidth, window.innerWidth - menuWidth - 8));
      setCoords({ top, left });
    }
    setOpen((prev) => !prev);
  };

  const primaryVariant = primary?.variant ?? 'secondary';
  const safeItems = items.filter((item) => !item.danger);
  const dangerItems = items.filter((item) => item.danger);

  const dropdownMenu =
    open && typeof document !== 'undefined'
      ? createPortal(
          <div
            ref={menuRef}
            className="row-action-dropdown"
            role="menu"
            style={{ top: coords.top, left: coords.left }}
            onClick={(e) => e.stopPropagation()}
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
          </div>,
          document.body,
        )
      : null;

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

          {dropdownMenu}
        </>
      )}
    </div>
  );
}
