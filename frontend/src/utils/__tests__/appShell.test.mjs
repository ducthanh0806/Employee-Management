import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  readSidebarCollapsed,
  SIDEBAR_COLLAPSED_STORAGE_KEY,
  writeSidebarCollapsed,
} from '../sidebarState.ts';
import {
  formatDocumentTitle,
  resolveRouteTitleKey,
  ROUTE_TITLE_KEYS,
} from '../pageTitle.ts';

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
