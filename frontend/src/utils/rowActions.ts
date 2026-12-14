import type { FloatingRect } from './floatingPosition.ts';

export type RowActionVariant = 'default' | 'primary' | 'success' | 'danger';

export interface RowActionMeta {
  key: string;
  label: string;
  variant?: RowActionVariant;
  disabled?: boolean;
  disabledReason?: string;
  prominent?: boolean;
}

export interface PartitionedRowActions<T extends RowActionMeta> {
  normal: T[];
  danger: T[];
  ordered: T[];
  hasDangerGroupSeparator: boolean;
}

/**
 * Splits row actions into normal (non-danger) and danger groups,
 * always placing danger actions at the end while preserving relative order.
 */
export function partitionRowActions<T extends RowActionMeta>(
  actions: readonly T[],
): PartitionedRowActions<T> {
  const normal: T[] = [];
  const danger: T[] = [];

  for (const action of actions) {
    if (action.variant === 'danger') {
      danger.push(action);
    } else {
      normal.push(action);
    }
  }

  return {
    normal,
    danger,
    ordered: [...normal, ...danger],
    hasDangerGroupSeparator: normal.length > 0 && danger.length > 0,
  };
}

/**
 * Returns the tooltip text for an action: the disabled reason when disabled and non-empty,
 * otherwise the action label.
 */
export function resolveRowActionTooltip(
  action: Pick<RowActionMeta, 'label' | 'disabled' | 'disabledReason'>,
): string {
  if (action.disabled && action.disabledReason) {
    const trimmed = action.disabledReason.trim();
    if (trimmed.length > 0) {
      return trimmed;
    }
  }
  return action.label;
}

/**
 * Determines whether an action can currently be activated.
 */
export function canActivateRowAction(action: Pick<RowActionMeta, 'disabled'>): boolean {
  return !action.disabled;
}

export interface TooltipPositionInput {
  triggerRect: FloatingRect;
  tooltipWidth: number;
  tooltipHeight: number;
  viewportWidth: number;
  viewportHeight: number;
  gap?: number;
  margin?: number;
}

export interface TooltipPositionResult {
  top: number;
  left: number;
  placement: 'top' | 'bottom';
}

/**
 * Computes fixed viewport coordinates for a centered tooltip, preferring above the trigger
 * and flipping below near the top edge while clamping within viewport margins.
 */
export function computeTooltipPosition({
  triggerRect,
  tooltipWidth,
  tooltipHeight,
  viewportWidth,
  viewportHeight,
  gap = 8,
  margin = 8,
}: TooltipPositionInput): TooltipPositionResult {
  const canPlaceTop = triggerRect.top >= tooltipHeight + gap + margin;
  const placement: 'top' | 'bottom' = canPlaceTop ? 'top' : 'bottom';

  const rawTop =
    placement === 'top'
      ? triggerRect.top - tooltipHeight - gap
      : triggerRect.bottom + gap;
  const maxTop = Math.max(margin, viewportHeight - tooltipHeight - margin);
  const top = Math.max(margin, Math.min(rawTop, maxTop));

  const triggerCenter = triggerRect.left + triggerRect.width / 2;
  const rawLeft = triggerCenter - tooltipWidth / 2;
  const maxLeft = Math.max(margin, viewportWidth - tooltipWidth - margin);
  const left = Math.max(margin, Math.min(rawLeft, maxLeft));

  return { top, left, placement };
}
