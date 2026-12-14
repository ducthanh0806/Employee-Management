import { useCallback, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { computeFloatingPosition } from '../utils/floatingPosition';
import { useFloatingPopover } from './useFloatingPopover';

export interface CustomSelectOption {
  value: string;
  label: string;
  disabled?: boolean;
}

interface CustomSelectProps {
  value: string;
  options: CustomSelectOption[];
  onChange: (value: string) => void;
  disabled?: boolean;
  placeholder?: string;
  ariaLabel?: string;
  id?: string;
  className?: string;
  size?: 'default' | 'sm';
  menuAlign?: 'left' | 'right';
}

interface MenuCoords {
  top: number;
  left: number;
  minWidth: number;
  maxHeight: number;
}

export function CustomSelect({
  value,
  options,
  onChange,
  disabled = false,
  placeholder,
  ariaLabel,
  id,
  className,
  size = 'default',
  menuAlign = 'left',
}: CustomSelectProps) {
  const [open, setOpen] = useState(false);
  const [coords, setCoords] = useState<MenuCoords>({
    top: 0,
    left: 0,
    minWidth: 150,
    maxHeight: 260,
  });
  const wrapperRef = useRef<HTMLDivElement | null>(null);
  const triggerRef = useRef<HTMLButtonElement | null>(null);
  const menuRef = useRef<HTMLDivElement | null>(null);

  const selectedOption = options.find((opt) => opt.value === value);
  const displayLabel = selectedOption?.label ?? placeholder ?? '';

  const closeMenu = useCallback(() => {
    setOpen(false);
  }, []);

  const repositionMenu = useCallback(() => {
    if (!triggerRef.current || typeof window === 'undefined') return;
    const rect = triggerRef.current.getBoundingClientRect();
    const measured = menuRef.current?.getBoundingClientRect();
    const maxAllowedWidth = Math.min(360, window.innerWidth - 16);
    const minWidth = Math.min(Math.max(112, Math.round(rect.width)), maxAllowedWidth);
    const floatingWidth =
      measured?.width && measured.width > 0 ? Math.min(measured.width, maxAllowedWidth) : minWidth;
    const floatingHeight =
      measured?.height && measured.height > 0
        ? measured.height
        : Math.min(260, Math.max(60, options.length * 42 + 16));

    const pos = computeFloatingPosition({
      triggerRect: rect,
      floatingWidth,
      floatingHeight,
      viewportWidth: window.innerWidth,
      viewportHeight: window.innerHeight,
      align: menuAlign,
      gap: 6,
      margin: 8,
      maxHeightLimit: 260,
    });

    setCoords({
      top: pos.top,
      left: pos.left,
      minWidth,
      maxHeight: pos.maxHeight,
    });
  }, [options.length, menuAlign]);

  const handleMenuKeyDown = useCallback((event: KeyboardEvent) => {
    if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return;
    const menuEl = menuRef.current;
    if (!menuEl) return;
    const buttons = Array.from(
      menuEl.querySelectorAll<HTMLButtonElement>('button[role="option"]:not(:disabled)'),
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
    triggerContainerRef: wrapperRef,
    triggerRef,
    floatingRef: menuRef,
    onClose: closeMenu,
    onReposition: repositionMenu,
    onKeyDown: handleMenuKeyDown,
  });

  const handleToggle = () => {
    if (disabled) return;
    if (!open) {
      repositionMenu();
    }
    setOpen((prev) => !prev);
  };

  const menuContent =
    open && typeof document !== 'undefined'
      ? createPortal(
          <div
            ref={menuRef}
            className="custom-select-menu custom-select-menu-portal"
            role="listbox"
            aria-label={ariaLabel}
            style={{
              top: coords.top,
              left: coords.left,
              minWidth: coords.minWidth,
              maxHeight: coords.maxHeight,
            }}
            onClick={(e) => e.stopPropagation()}
          >
            {options.map((opt) => {
              const isSelected = opt.value === value;
              return (
                <button
                  key={opt.value}
                  type="button"
                  role="option"
                  aria-selected={isSelected}
                  disabled={opt.disabled}
                  className={`custom-select-option${isSelected ? ' active' : ''}`}
                  onClick={() => {
                    if (opt.disabled) return;
                    onChange(opt.value);
                    setOpen(false);
                    triggerRef.current?.focus();
                  }}
                >
                  <span>{opt.label}</span>
                  {isSelected && (
                    <svg
                      width="15"
                      height="15"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="2.4"
                      aria-hidden="true"
                    >
                      <polyline points="20 6 9 17 4 12" />
                    </svg>
                  )}
                </button>
              );
            })}
          </div>,
          document.body,
        )
      : null;

  return (
    <div
      ref={wrapperRef}
      className={`custom-select${size === 'sm' ? ' custom-select-sm' : ''}${
        className ? ` ${className}` : ''
      }`}
    >
      <button
        ref={triggerRef}
        id={id}
        type="button"
        className={`custom-select-trigger${open ? ' open' : ''}`}
        disabled={disabled}
        aria-label={ariaLabel}
        aria-haspopup="listbox"
        aria-expanded={open}
        onClick={handleToggle}
      >
        <span className="custom-select-value">{displayLabel}</span>
        <svg
          className="custom-select-chevron"
          width="14"
          height="14"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2"
          aria-hidden="true"
        >
          <polyline points="6 9 12 15 18 9" />
        </svg>
      </button>

      {menuContent}
    </div>
  );
}
