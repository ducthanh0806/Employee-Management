import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  MAX_BULK_APPROVE_COUNT,
  getBulkApproveGuardState,
} from '../bulkApproveGuard.ts';

describe('bulkApproveGuard utilities', () => {
  it('blocks submission when zero items are selected without exceeding limit', () => {
    assert.deepEqual(getBulkApproveGuardState(0), {
      isEmpty: true,
      exceedsLimit: false,
      canSubmit: false,
      maxCount: MAX_BULK_APPROVE_COUNT,
    });
  });

  it('allows submission up to and including 100 selected items', () => {
    assert.deepEqual(getBulkApproveGuardState(1), {
      isEmpty: false,
      exceedsLimit: false,
      canSubmit: true,
      maxCount: 100,
    });
    assert.deepEqual(getBulkApproveGuardState(100), {
      isEmpty: false,
      exceedsLimit: false,
      canSubmit: true,
      maxCount: 100,
    });
  });

  it('disables submission and flags limit exceeded when selection is over 100', () => {
    assert.deepEqual(getBulkApproveGuardState(101), {
      isEmpty: false,
      exceedsLimit: true,
      canSubmit: false,
      maxCount: 100,
    });
  });

  it('respects custom maxCount boundary', () => {
    assert.equal(getBulkApproveGuardState(5, 5).canSubmit, true);
    assert.equal(getBulkApproveGuardState(5, 5).exceedsLimit, false);
    assert.equal(getBulkApproveGuardState(6, 5).canSubmit, false);
    assert.equal(getBulkApproveGuardState(6, 5).exceedsLimit, true);
  });
});
