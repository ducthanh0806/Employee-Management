import { useCallback, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { useLanguage } from '../context/LanguageContext';
import { computeFloatingPosition } from '../utils/floatingPosition';
import { useFloatingPopover } from './useFloatingPopover';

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

  const closeMenu = useCallback(() => {
    setOpen(false);
  }, []);

  const repositionMenu = useCallback(() => {
    if (!triggerRef.current || typeof window === 'undefined') return;
    const rect = triggerRef.current.getBoundingClientRect();
    const measured = menuRef.current?.getBoundingClientRect();
    const hasDivider =
      items.some((item) => !item.danger) && items.some((item) => item.danger);
    const floatingWidth = measured?.width && measured.width > 0 ? measured.width : 188;
    const floatingHeight =
      measured?.height && measured.height > 0
        ? measured.height
        : items.length * 36 + (hasDivider ? 10 : 0) + 16;

    const pos = computeFloatingPosition({
      triggerRect: rect,
      floatingWidth,
      floatingHeight,
      viewportWidth: window.innerWidth,
      viewportHeight: window.innerHeight,
      align: 'right',
      gap: 4,
      margin: 8,
      maxHeightLimit: 320,
    });
    setCoords({ top: pos.top, left: pos.left });
  }, [items]);

  const handleMenuKeyDown = useCallback((event: KeyboardEvent) => {
    if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return;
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
  }, []);

  useFloatingPopover({
    open,
    triggerContainerRef: containerRef,
    triggerRef,
    floatingRef: menuRef,
    onClose: closeMenu,
    onReposition: repositionMenu,
    onKeyDown: handleMenuKeyDown,
  });

  if (!primary && items.length === 0) {
    return <span>—</span>;
  }

  const toggleMenu = () => {
    if (!open) {
      repositionMenu();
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
