export const SIDEBAR_COLLAPSED_STORAGE_KEY = 'app_sidebar_collapsed';

export function readSidebarCollapsed(
  storage?: Pick<Storage, 'getItem'> | null,
): boolean {
  try {
    const target =
      storage !== undefined
        ? storage
        : typeof window !== 'undefined'
          ? window.localStorage
          : null;
    if (!target) {
      return false;
    }
    const raw = target.getItem(SIDEBAR_COLLAPSED_STORAGE_KEY);
    return raw === 'true' || raw === '1';
  } catch {
    return false;
  }
}

export function writeSidebarCollapsed(
  collapsed: boolean,
  storage?: Pick<Storage, 'setItem'> | null,
): boolean {
  try {
    const target =
      storage !== undefined
        ? storage
        : typeof window !== 'undefined'
          ? window.localStorage
          : null;
    if (!target) {
      return false;
    }
    target.setItem(SIDEBAR_COLLAPSED_STORAGE_KEY, collapsed ? 'true' : 'false');
    return true;
  } catch {
    return false;
  }
}

export type SidebarToggleLabelKey =
  | 'nav.collapseSidebar'
  | 'nav.expandSidebar'
  | 'nav.openMenu'
  | 'nav.closeMenu';

export interface SidebarToggleStateInput {
  isDesktop: boolean;
  sidebarCollapsed: boolean;
  drawerOpen: boolean;
}

export interface SidebarToggleStateResult {
  mode: 'pinned' | 'drawer';
  expanded: boolean;
  labelKey: SidebarToggleLabelKey;
}

/**
 * Resolves the mode, aria-expanded value, and i18n label key for the unified
 * header sidebar toggle button across desktop (>=1024px) and mobile (<1024px).
 */
export function resolveSidebarToggleState({
  isDesktop,
  sidebarCollapsed,
  drawerOpen,
}: SidebarToggleStateInput): SidebarToggleStateResult {
  if (isDesktop) {
    return {
      mode: 'pinned',
      expanded: !sidebarCollapsed,
      labelKey: sidebarCollapsed ? 'nav.expandSidebar' : 'nav.collapseSidebar',
    };
  }
  return {
    mode: 'drawer',
    expanded: drawerOpen,
    labelKey: drawerOpen ? 'nav.closeMenu' : 'nav.openMenu',
  };
}

export interface ShortcutTargetLike {
  tagName?: string;
  isContentEditable?: boolean;
  getAttribute?: (name: string) => string | null;
  closest?: (selector: string) => unknown;
}

const EDITABLE_TAG_NAMES = new Set(['INPUT', 'TEXTAREA', 'SELECT']);

/**
 * Returns true when keyboard shortcuts should be ignored because the user is
 * interacting with a form field or contenteditable region.
 */
export function isEditableShortcutTarget(target: unknown): boolean {
  if (!target || typeof target !== 'object') {
    return false;
  }
  const el = target as ShortcutTargetLike;
  const tagName = typeof el.tagName === 'string' ? el.tagName.toUpperCase() : '';
  if (EDITABLE_TAG_NAMES.has(tagName)) {
    return true;
  }
  if (el.isContentEditable === true) {
    return true;
  }
  const contentEditableAttr = el.getAttribute?.('contenteditable');
  if (
    contentEditableAttr === '' ||
    contentEditableAttr === 'true' ||
    contentEditableAttr === 'plaintext-only'
  ) {
    return true;
  }
  if (
    typeof el.closest === 'function' &&
    el.closest('[contenteditable=""], [contenteditable="true"], [contenteditable="plaintext-only"]')
  ) {
    return true;
  }
  return false;
}

export interface ShortcutKeyEventLike {
  key: string;
  ctrlKey?: boolean;
  metaKey?: boolean;
  altKey?: boolean;
  shiftKey?: boolean;
}

/**
 * Matches Ctrl+B (or Cmd+B on macOS) without Alt/Shift modifiers.
 */
export function isSidebarToggleShortcut(event: ShortcutKeyEventLike): boolean {
  return (
    Boolean(event.ctrlKey || event.metaKey) &&
    !event.altKey &&
    !event.shiftKey &&
    event.key.toLowerCase() === 'b'
  );
}
