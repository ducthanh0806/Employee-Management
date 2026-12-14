import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react';
import {
  computeHorizontalScrollState,
  type HorizontalScrollState,
} from '../utils/scrollShadow';

interface LayoutWrapperProps {
  children: ReactNode;
  className?: string;
}

export function ListPageLayout({ children, className }: LayoutWrapperProps) {
  return (
    <div className={`list-page-layout${className ? ` ${className}` : ''}`}>
      {children}
    </div>
  );
}

export function PageScrollContainer({ children, className }: LayoutWrapperProps) {
  return (
    <div className={`page-scroll-content${className ? ` ${className}` : ''}`}>
      {children}
    </div>
  );
}

export interface DataTableCardProps {
  children: ReactNode;
  header?: ReactNode;
  footer?: ReactNode;
  ariaLabel: string;
  scrollResetKey?: string | number;
  stickyFirstCol?: boolean;
  stickyLastCol?: boolean;
  embedded?: boolean;
  className?: string;
}

export function DataTableCard({
  children,
  header,
  footer,
  ariaLabel,
  scrollResetKey,
  stickyFirstCol = false,
  stickyLastCol = true,
  embedded = false,
  className,
}: DataTableCardProps) {
  const scrollRef = useRef<HTMLDivElement | null>(null);
  const [scrollState, setScrollState] = useState<HorizontalScrollState>({
    isScrolledLeft: false,
    canScrollRight: false,
  });

  const updateScrollState = useCallback(() => {
    const el = scrollRef.current;
    if (!el) return;
    const next = computeHorizontalScrollState(
      el.scrollLeft,
      el.clientWidth,
      el.scrollWidth,
    );
    setScrollState((prev) =>
      prev.isScrolledLeft === next.isScrolledLeft &&
      prev.canScrollRight === next.canScrollRight
        ? prev
        : next,
    );
  }, []);

  useEffect(() => {
    if (scrollResetKey !== undefined && scrollRef.current) {
      scrollRef.current.scrollTop = 0;
    }
    updateScrollState();
  }, [scrollResetKey, updateScrollState]);

  useEffect(() => {
    const el = scrollRef.current;
    if (!el) return;

    updateScrollState();

    const handleScroll = () => updateScrollState();
    el.addEventListener('scroll', handleScroll, { passive: true });
    window.addEventListener('resize', handleScroll);

    let observer: ResizeObserver | null = null;
    if (typeof ResizeObserver !== 'undefined') {
      observer = new ResizeObserver(handleScroll);
      observer.observe(el);
      const tableEl = el.querySelector('table');
      if (tableEl) {
        observer.observe(tableEl);
      }
    }

    return () => {
      el.removeEventListener('scroll', handleScroll);
      window.removeEventListener('resize', handleScroll);
      observer?.disconnect();
    };
  }, [updateScrollState]);

  const scrollClassNames = [
    'table-wrapper',
    'table-wrapper-sticky',
    'data-table-scroll',
    stickyFirstCol ? 'table-sticky-first-col' : '',
    stickyLastCol ? '' : 'table-no-sticky-last-col',
    scrollState.isScrolledLeft ? 'is-scrolled-left' : '',
    scrollState.canScrollRight ? 'can-scroll-right' : '',
  ]
    .filter(Boolean)
    .join(' ');

  return (
    <div
      className={`card data-table-card${embedded ? ' data-table-card-embedded' : ''}${
        className ? ` ${className}` : ''
      }`}
    >
      {header && <div className="data-table-header">{header}</div>}

      <div
        className={`data-table-scroll-wrap${
          scrollState.canScrollRight ? ' can-scroll-right' : ''
        }`}
      >
        <div
          ref={scrollRef}
          className={scrollClassNames}
          tabIndex={0}
          role="region"
          aria-label={ariaLabel}
        >
          {children}
        </div>
      </div>

      {footer && <div className="data-table-footer">{footer}</div>}
    </div>
  );
}
