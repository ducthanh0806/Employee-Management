import { useEffect, useRef, type ReactNode } from 'react';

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

  useEffect(() => {
    if (scrollResetKey === undefined) return;
    if (scrollRef.current) {
      scrollRef.current.scrollTop = 0;
    }
  }, [scrollResetKey]);

  const scrollClassNames = [
    'table-wrapper',
    'table-wrapper-sticky',
    'data-table-scroll',
    stickyFirstCol ? 'table-sticky-first-col' : '',
    stickyLastCol ? '' : 'table-no-sticky-last-col',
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
        ref={scrollRef}
        className={scrollClassNames}
        tabIndex={0}
        role="region"
        aria-label={ariaLabel}
      >
        {children}
      </div>

      {footer && <div className="data-table-footer">{footer}</div>}
    </div>
  );
}
