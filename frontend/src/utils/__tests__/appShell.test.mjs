import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  isEditableShortcutTarget,
  isSidebarToggleShortcut,
  readSidebarCollapsed,
  resolveSidebarToggleState,
  SIDEBAR_COLLAPSED_STORAGE_KEY,
  writeSidebarCollapsed,
} from '../sidebarState.ts';
import {
  formatDocumentTitle,
  resolveRouteTitleKey,
  ROUTE_TITLE_KEYS,
} from '../pageTitle.ts';
import {
  computeFloatingPosition,
  shouldDismissOnScroll,
} from '../floatingPosition.ts';
import { computeHorizontalScrollState } from '../scrollShadow.ts';

function createMemoryStorage(initial = {}) {
  const map = new Map(Object.entries(initial));
  return {
    getItem(key) {
      return map.has(key) ? map.get(key) : null;
    },
    setItem(key, value) {
      map.set(key, String(value));
    },
  };
}

describe('sidebarState utilities', () => {
  it('defaults to false when storage is empty or null', () => {
    const empty = createMemoryStorage();
    assert.equal(readSidebarCollapsed(empty), false);
    assert.equal(readSidebarCollapsed(null), false);
  });

  it('reads true for "true" and "1", false otherwise', () => {
    assert.equal(
      readSidebarCollapsed(createMemoryStorage({ [SIDEBAR_COLLAPSED_STORAGE_KEY]: 'true' })),
      true,
    );
    assert.equal(
      readSidebarCollapsed(createMemoryStorage({ [SIDEBAR_COLLAPSED_STORAGE_KEY]: '1' })),
      true,
    );
    assert.equal(
      readSidebarCollapsed(createMemoryStorage({ [SIDEBAR_COLLAPSED_STORAGE_KEY]: 'false' })),
      false,
    );
  });

  it('writes collapsed state and persists across reads', () => {
    const storage = createMemoryStorage();
    assert.equal(writeSidebarCollapsed(true, storage), true);
    assert.equal(readSidebarCollapsed(storage), true);
    assert.equal(writeSidebarCollapsed(false, storage), true);
    assert.equal(readSidebarCollapsed(storage), false);
  });

  it('handles storage errors safely without throwing', () => {
    const brokenStorage = {
      getItem() {
        throw new Error('SecurityError');
      },
      setItem() {
        throw new Error('QuotaExceededError');
      },
    };
    assert.equal(readSidebarCollapsed(brokenStorage), false);
    assert.equal(writeSidebarCollapsed(true, brokenStorage), false);
    assert.equal(writeSidebarCollapsed(true, null), false);
  });

  it('resolves pinned vs drawer toggle state and label keys by breakpoint', () => {
    assert.deepEqual(
      resolveSidebarToggleState({ isDesktop: true, sidebarCollapsed: false, drawerOpen: false }),
      { mode: 'pinned', expanded: true, labelKey: 'nav.collapseSidebar' },
    );
    assert.deepEqual(
      resolveSidebarToggleState({ isDesktop: true, sidebarCollapsed: true, drawerOpen: false }),
      { mode: 'pinned', expanded: false, labelKey: 'nav.expandSidebar' },
    );
    assert.deepEqual(
      resolveSidebarToggleState({ isDesktop: false, sidebarCollapsed: true, drawerOpen: false }),
      { mode: 'drawer', expanded: false, labelKey: 'nav.openMenu' },
    );
    assert.deepEqual(
      resolveSidebarToggleState({ isDesktop: false, sidebarCollapsed: false, drawerOpen: true }),
      { mode: 'drawer', expanded: true, labelKey: 'nav.closeMenu' },
    );
  });

  it('ignores shortcuts inside input, textarea, select, and contenteditable targets', () => {
    assert.equal(isEditableShortcutTarget(null), false);
    assert.equal(isEditableShortcutTarget({ tagName: 'BUTTON' }), false);
    assert.equal(isEditableShortcutTarget({ tagName: 'input' }), true);
    assert.equal(isEditableShortcutTarget({ tagName: 'TEXTAREA' }), true);
    assert.equal(isEditableShortcutTarget({ tagName: 'SELECT' }), true);
    assert.equal(isEditableShortcutTarget({ tagName: 'DIV', isContentEditable: true }), true);
    assert.equal(
      isEditableShortcutTarget({
        tagName: 'DIV',
        getAttribute: (name) => (name === 'contenteditable' ? 'true' : null),
      }),
      true,
    );
    assert.equal(
      isEditableShortcutTarget({
        tagName: 'SPAN',
        closest: (selector) => (selector.includes('contenteditable') ? {} : null),
      }),
      true,
    );
  });

  it('matches Ctrl+B and Cmd+B without Alt/Shift modifiers', () => {
    assert.equal(isSidebarToggleShortcut({ key: 'b', ctrlKey: true }), true);
    assert.equal(isSidebarToggleShortcut({ key: 'B', metaKey: true }), true);
    assert.equal(isSidebarToggleShortcut({ key: 'b', ctrlKey: true, shiftKey: true }), false);
    assert.equal(isSidebarToggleShortcut({ key: 'b', ctrlKey: true, altKey: true }), false);
    assert.equal(isSidebarToggleShortcut({ key: 'b' }), false);
    assert.equal(isSidebarToggleShortcut({ key: 'k', ctrlKey: true }), false);
  });
});

describe('pageTitle utilities', () => {
  it('resolves known routes including trailing slash variants', () => {
    for (const [route, key] of Object.entries(ROUTE_TITLE_KEYS)) {
      assert.equal(resolveRouteTitleKey(route), key);
      assert.equal(resolveRouteTitleKey(`${route}/`), key);
    }
  });

  it('returns null for unknown routes', () => {
    assert.equal(resolveRouteTitleKey('/unknown-route'), null);
    assert.equal(resolveRouteTitleKey('/'), null);
  });

  it('formats document title as "<Page> · <Brand>" or falls back to brand', () => {
    assert.equal(
      formatDocumentTitle('Bảng lương', 'Quản lý Nhân sự'),
      'Bảng lương · Quản lý Nhân sự',
    );
    assert.equal(formatDocumentTitle(null, 'Quản lý Nhân sự'), 'Quản lý Nhân sự');
    assert.equal(formatDocumentTitle('   ', 'Quản lý Nhân sự'), 'Quản lý Nhân sự');
  });
});

describe('floatingPosition utilities', () => {
  it('opens downward when sufficient space exists below trigger', () => {
    const pos = computeFloatingPosition({
      triggerRect: { top: 100, bottom: 138, left: 40, right: 200, width: 160, height: 38 },
      floatingWidth: 200,
      floatingHeight: 180,
      viewportWidth: 1280,
      viewportHeight: 800,
      align: 'left',
      gap: 6,
      margin: 8,
    });
    assert.equal(pos.openUp, false);
    assert.equal(pos.top, 144);
    assert.equal(pos.left, 40);
  });

  it('flips upward when near bottom edge of viewport', () => {
    const pos = computeFloatingPosition({
      triggerRect: { top: 720, bottom: 750, left: 1180, right: 1250, width: 70, height: 30 },
      floatingWidth: 188,
      floatingHeight: 160,
      viewportWidth: 1280,
      viewportHeight: 800,
      align: 'right',
      gap: 4,
      margin: 8,
    });
    assert.equal(pos.openUp, true);
    assert.equal(pos.top, 556);
    assert.equal(pos.left, 1062);
  });

  it('clamps left position within viewport margins', () => {
    const pos = computeFloatingPosition({
      triggerRect: { top: 100, bottom: 138, left: 320, right: 380, width: 60, height: 38 },
      floatingWidth: 300,
      floatingHeight: 200,
      viewportWidth: 390,
      viewportHeight: 844,
      align: 'left',
    });
    assert.equal(pos.left, 82);
  });

  it('dismisses on external scroll and null target', () => {
    assert.equal(shouldDismissOnScroll(null, null, null), true);
  });
});

describe('scrollShadow utilities', () => {
  it('returns false for both shadows when content fits container', () => {
    assert.deepEqual(computeHorizontalScrollState(0, 800, 800), {
      isScrolledLeft: false,
      canScrollRight: false,
    });
  });

  it('detects right shadow initially, both in middle, and left shadow at end', () => {
    assert.deepEqual(computeHorizontalScrollState(0, 390, 920), {
      isScrolledLeft: false,
      canScrollRight: true,
    });
    assert.deepEqual(computeHorizontalScrollState(200, 390, 920), {
      isScrolledLeft: true,
      canScrollRight: true,
    });
    assert.deepEqual(computeHorizontalScrollState(530, 390, 920), {
      isScrolledLeft: true,
      canScrollRight: false,
    });
  });
});
