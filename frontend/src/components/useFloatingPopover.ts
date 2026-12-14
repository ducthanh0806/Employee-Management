import { useEffect, useLayoutEffect, type RefObject } from 'react';
import { shouldDismissOnScroll } from '../utils/floatingPosition';

interface UseFloatingPopoverOptions {
  open: boolean;
  triggerContainerRef: RefObject<HTMLElement | null>;
  triggerRef: RefObject<HTMLElement | null>;
  floatingRef: RefObject<HTMLElement | null>;
  onClose: () => void;
  onReposition?: () => void;
  onKeyDown?: (event: KeyboardEvent) => void;
}

export function useFloatingPopover({
  open,
  triggerContainerRef,
  triggerRef,
  floatingRef,
  onClose,
  onReposition,
  onKeyDown,
}: UseFloatingPopoverOptions) {
  useLayoutEffect(() => {
    if (!open || !onReposition) return;
    onReposition();
  }, [open, onReposition]);

  useEffect(() => {
    if (!open) return;

    const handleMouseDown = (event: MouseEvent) => {
      const target = event.target as Node;
      const inTrigger = triggerContainerRef.current?.contains(target) ?? false;
      const inFloating = floatingRef.current?.contains(target) ?? false;
      if (!inTrigger && !inFloating) {
        onClose();
      }
    };

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.stopPropagation();
        onClose();
        triggerRef.current?.focus();
        return;
      }
      if (event.key === 'Tab') {
        onClose();
        return;
      }
      onKeyDown?.(event);
    };

    const handleScroll = (event: Event) => {
      if (shouldDismissOnScroll(event.target, triggerRef.current, floatingRef.current)) {
        onClose();
      }
    };

    const handleResize = () => {
      onClose();
    };

    document.addEventListener('mousedown', handleMouseDown);
    document.addEventListener('keydown', handleKeyDown);
    window.addEventListener('scroll', handleScroll, true);
    window.addEventListener('resize', handleResize);
    window.addEventListener('orientationchange', handleResize);

    const vv = window.visualViewport;
    vv?.addEventListener('resize', handleResize);
    vv?.addEventListener('scroll', handleResize);

    return () => {
      document.removeEventListener('mousedown', handleMouseDown);
      document.removeEventListener('keydown', handleKeyDown);
      window.removeEventListener('scroll', handleScroll, true);
      window.removeEventListener('resize', handleResize);
      window.removeEventListener('orientationchange', handleResize);
      vv?.removeEventListener('resize', handleResize);
      vv?.removeEventListener('scroll', handleResize);
    };
  }, [open, triggerContainerRef, triggerRef, floatingRef, onClose, onKeyDown]);
}
