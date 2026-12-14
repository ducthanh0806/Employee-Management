export interface FloatingRect {
  top: number;
  bottom: number;
  left: number;
  right: number;
  width: number;
  height: number;
}

export interface FloatingPositionInput {
  triggerRect: FloatingRect;
  floatingWidth: number;
  floatingHeight: number;
  viewportWidth: number;
  viewportHeight: number;
  align?: 'left' | 'right';
  gap?: number;
  margin?: number;
  maxHeightLimit?: number;
}

export interface FloatingPositionResult {
  top: number;
  left: number;
  openUp: boolean;
  maxHeight: number;
}

export function computeFloatingPosition({
  triggerRect,
  floatingWidth,
  floatingHeight,
  viewportWidth,
  viewportHeight,
  align = 'left',
  gap = 6,
  margin = 8,
  maxHeightLimit = 260,
}: FloatingPositionInput): FloatingPositionResult {
  const spaceBelow = viewportHeight - triggerRect.bottom;
  const spaceAbove = triggerRect.top;
  const openUp = spaceBelow < floatingHeight && spaceAbove > spaceBelow;

  const availableVertical = Math.max(0, (openUp ? spaceAbove : spaceBelow) - gap - margin);
  const maxHeight = Math.max(120, Math.min(maxHeightLimit, availableVertical));
  const effectiveHeight = Math.min(floatingHeight, maxHeight);

  const top = openUp
    ? Math.max(margin, triggerRect.top - effectiveHeight - gap)
    : Math.min(
        triggerRect.bottom + gap,
        Math.max(margin, viewportHeight - effectiveHeight - margin),
      );

  const preferredLeft =
    align === 'right' ? triggerRect.right - floatingWidth : triggerRect.left;
  const maxLeft = Math.max(margin, viewportWidth - floatingWidth - margin);
  const left = Math.max(margin, Math.min(preferredLeft, maxLeft));

  return { top, left, openUp, maxHeight };
}

export function shouldDismissOnScroll(
  target: EventTarget | null,
  triggerEl: Node | null,
  floatingEl: Node | null,
): boolean {
  if (!target) return true;
  if (typeof Node !== 'undefined' && target instanceof Node) {
    if (floatingEl && floatingEl.contains(target)) {
      return false;
    }
    if (triggerEl && target.contains(triggerEl)) {
      return true;
    }
  }
  return true;
}
