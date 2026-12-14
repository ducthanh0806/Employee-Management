import {
  useCallback,
  useEffect,
  useId,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
  type MouseEvent,
  type ReactNode,
} from 'react';
import { createPortal } from 'react-dom';
import {
  canActivateRowAction,
  computeTooltipPosition,
  partitionRowActions,
  resolveRowActionTooltip,
  type RowActionVariant,
} from '../utils/rowActions';

export type { RowActionVariant };

export interface RowActionItem {
  key: string;
  label: string;
  icon: ReactNode;
  variant?: RowActionVariant;
  disabled?: boolean;
  disabledReason?: string;
  prominent?: boolean;
  onClick: () => void;
}

export interface RowActionsProps {
  actions: RowActionItem[];
  ariaLabel?: string;
}

interface ActiveTooltipState {
  key: string;
  text: string;
  triggerEl: HTMLButtonElement;
}

export function RowActions({ actions, ariaLabel }: RowActionsProps) {
  const tooltipId = useId();
  const [activeTooltip, setActiveTooltip] = useState<ActiveTooltipState | null>(null);
  const [tooltipCoords, setTooltipCoords] = useState<{ top: number; left: number } | null>(
    null,
  );
  const tooltipRef = useRef<HTMLDivElement | null>(null);
  const focusOpenedAtRef = useRef<number>(0);

  const { normal, danger, hasDangerGroupSeparator } = useMemo(
    () => partitionRowActions(actions),
    [actions],
  );

  const hideTooltip = useCallback(() => {
    setActiveTooltip(null);
    setTooltipCoords(null);
  }, []);

  const showTooltip = useCallback(
    (action: RowActionItem, triggerEl: HTMLButtonElement, fromFocus = false) => {
      if (fromFocus) {
        focusOpenedAtRef.current = performance.now();
      } else {
        focusOpenedAtRef.current = 0;
      }
      setActiveTooltip({
        key: action.key,
        text: resolveRowActionTooltip(action),
        triggerEl,
      });
    },
    [],
  );

  const updateTooltipPosition = useCallback(() => {
    if (!activeTooltip || !tooltipRef.current || typeof window === 'undefined') return;
    const triggerRect = activeTooltip.triggerEl.getBoundingClientRect();
    const tooltipRect = tooltipRef.current.getBoundingClientRect();
    const pos = computeTooltipPosition({
      triggerRect,
      tooltipWidth: tooltipRect.width > 0 ? tooltipRect.width : 160,
      tooltipHeight: tooltipRect.height > 0 ? tooltipRect.height : 32,
      viewportWidth: window.innerWidth,
      viewportHeight: window.innerHeight,
    });
    setTooltipCoords({ top: pos.top, left: pos.left });
  }, [activeTooltip]);

  useLayoutEffect(() => {
    if (!activeTooltip) return;
    updateTooltipPosition();
  }, [activeTooltip, updateTooltipPosition]);

  useEffect(() => {
    if (!activeTooltip) return;
    const handleScroll = () => {
      // Ignore browser auto-scroll triggered while focusing an off-screen button.
      if (focusOpenedAtRef.current > 0 && performance.now() - focusOpenedAtRef.current < 100) {
        updateTooltipPosition();
        return;
      }
      hideTooltip();
    };
    const handleResize = () => hideTooltip();
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        hideTooltip();
      }
    };
    window.addEventListener('scroll', handleScroll, true);
    window.addEventListener('resize', handleResize);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      window.removeEventListener('scroll', handleScroll, true);
      window.removeEventListener('resize', handleResize);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [activeTooltip, hideTooltip, updateTooltipPosition]);

  if (actions.length === 0) {
    return <span className="row-actions-empty">—</span>;
  }

  const handleActionClick = (
    event: MouseEvent<HTMLButtonElement>,
    action: RowActionItem,
  ) => {
    if (!canActivateRowAction(action)) {
      event.preventDefault();
      return;
    }
    hideTooltip();
    action.onClick();
  };

  const renderButton = (action: RowActionItem) => {
    const variant = action.variant ?? 'default';
    const isDisabled = Boolean(action.disabled);
    const isTooltipOpen = activeTooltip?.key === action.key;
    const hasDistinctDescription = Boolean(
      isTooltipOpen && activeTooltip && activeTooltip.text !== action.label,
    );
    const classNames = [
      'row-action-btn',
      `is-${variant}`,
      action.prominent ? 'is-prominent' : '',
      isDisabled ? 'is-disabled' : '',
    ]
      .filter(Boolean)
      .join(' ');

    return (
      <button
        key={action.key}
        type="button"
        className={classNames}
        aria-label={action.label}
        aria-disabled={isDisabled ? 'true' : undefined}
        aria-describedby={hasDistinctDescription ? tooltipId : undefined}
        onClick={(event) => handleActionClick(event, action)}
        onMouseEnter={(event) => showTooltip(action, event.currentTarget, false)}
        onMouseLeave={() => {
          setActiveTooltip((prev) => (prev?.key === action.key ? null : prev));
        }}
        onFocus={(event) => showTooltip(action, event.currentTarget, true)}
        onBlur={() => {
          setActiveTooltip((prev) => (prev?.key === action.key ? null : prev));
        }}
      >
        <span className="row-action-icon" aria-hidden="true">
          {action.icon}
        </span>
      </button>
    );
  };

  const tooltipPortal =
    activeTooltip && typeof document !== 'undefined'
      ? createPortal(
          <div
            ref={tooltipRef}
            id={tooltipId}
            role="tooltip"
            className="row-action-tooltip"
            style={
              tooltipCoords
                ? { top: tooltipCoords.top, left: tooltipCoords.left, opacity: 1 }
                : { top: -9999, left: -9999, opacity: 0 }
            }
          >
            {activeTooltip.text}
          </div>,
          document.body,
        )
      : null;

  return (
    <div className="row-actions" role={ariaLabel ? 'group' : undefined} aria-label={ariaLabel}>
      {normal.map(renderButton)}
      {hasDangerGroupSeparator && (
        <span className="row-actions-separator" aria-hidden="true" />
      )}
      {danger.map(renderButton)}
      {tooltipPortal}
    </div>
  );
}
