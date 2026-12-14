import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';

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

  useEffect(() => {
    if (!open) return;

    const handleMouseDown = (event: MouseEvent) => {
      const target = event.target as Node;
      const inTrigger = wrapperRef.current?.contains(target) ?? false;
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

  const handleToggle = () => {
    if (disabled) return;
    if (!open && triggerRef.current) {
      const rect = triggerRef.current.getBoundingClientRect();
      const estimatedMenuHeight = Math.min(260, Math.max(60, options.length * 42 + 16));
      const spaceBelow = window.innerHeight - rect.bottom;
      const spaceAbove = rect.top;
      const openUp = spaceBelow < estimatedMenuHeight && spaceAbove > spaceBelow;
      const maxHeight = Math.max(
        120,
        Math.min(260, (openUp ? spaceAbove : spaceBelow) - 14),
      );
      const actualHeight = Math.min(estimatedMenuHeight, maxHeight);
      const top = openUp
        ? Math.max(8, rect.top - actualHeight - 6)
        : Math.min(rect.bottom + 6, Math.max(8, window.innerHeight - actualHeight - 8));

      const minWidth = Math.max(112, Math.round(rect.width));
      const maxAllowedWidth = Math.min(360, window.innerWidth - 16);
      const clampedMinWidth = Math.min(minWidth, maxAllowedWidth);
      const preferredLeft =
        menuAlign === 'right' ? rect.right - clampedMinWidth : rect.left;
      const left = Math.max(
        8,
        Math.min(preferredLeft, window.innerWidth - clampedMinWidth - 8),
      );

      setCoords({
        top,
        left,
        minWidth: clampedMinWidth,
        maxHeight,
      });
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
