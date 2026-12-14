export interface HorizontalScrollState {
  isScrolledLeft: boolean;
  canScrollRight: boolean;
}

export function computeHorizontalScrollState(
  scrollLeft: number,
  clientWidth: number,
  scrollWidth: number,
  threshold = 1,
): HorizontalScrollState {
  if (scrollWidth <= clientWidth + threshold) {
    return { isScrolledLeft: false, canScrollRight: false };
  }
  const isScrolledLeft = scrollLeft > threshold;
  const canScrollRight = scrollWidth - clientWidth - scrollLeft > threshold;
  return { isScrolledLeft, canScrollRight };
}
