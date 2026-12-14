import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  canActivateRowAction,
  computeTooltipPosition,
  partitionRowActions,
  resolveRowActionTooltip,
} from '../rowActions.ts';

describe('rowActions utilities', () => {
  describe('partitionRowActions', () => {
    it('moves danger actions to the end while preserving relative order in each group', () => {
      const actions = [
        { key: 'delete', label: 'Xóa', variant: 'danger' },
        { key: 'view', label: 'Xem' },
        { key: 'resign', label: 'Nghỉ việc', variant: 'danger' },
        { key: 'edit', label: 'Sửa', variant: 'primary' },
      ];

      const result = partitionRowActions(actions);
      assert.deepEqual(
        result.normal.map((a) => a.key),
        ['view', 'edit'],
      );
      assert.deepEqual(
        result.danger.map((a) => a.key),
        ['delete', 'resign'],
      );
      assert.deepEqual(
        result.ordered.map((a) => a.key),
        ['view', 'edit', 'delete', 'resign'],
      );
      assert.equal(result.hasDangerGroupSeparator, true);
    });

    it('returns hasDangerGroupSeparator=false when only normal or only danger actions exist', () => {
      const onlyNormal = partitionRowActions([
        { key: 'view', label: 'Xem' },
        { key: 'edit', label: 'Sửa' },
      ]);
      assert.equal(onlyNormal.hasDangerGroupSeparator, false);
      assert.deepEqual(
        onlyNormal.ordered.map((a) => a.key),
        ['view', 'edit'],
      );

      const onlyDanger = partitionRowActions([
        { key: 'cancel', label: 'Hủy đơn', variant: 'danger' },
      ]);
      assert.equal(onlyDanger.hasDangerGroupSeparator, false);
      assert.deepEqual(
        onlyDanger.ordered.map((a) => a.key),
        ['cancel'],
      );
    });

    it('handles empty action list safely', () => {
      const empty = partitionRowActions([]);
      assert.deepEqual(empty, {
        normal: [],
        danger: [],
        ordered: [],
        hasDangerGroupSeparator: false,
      });
    });
  });

  describe('resolveRowActionTooltip', () => {
    it('returns label when action is enabled', () => {
      assert.equal(
        resolveRowActionTooltip({
          label: 'Chốt',
          disabled: false,
          disabledReason: 'Chỉ được chốt sau cuối tháng',
        }),
        'Chốt',
      );
    });

    it('returns trimmed disabledReason when action is disabled and reason is provided', () => {
      assert.equal(
        resolveRowActionTooltip({
          label: 'Chốt',
          disabled: true,
          disabledReason: '  Chỉ được chốt bảng lương sau khi kết thúc tháng 12/2026.  ',
        }),
        'Chỉ được chốt bảng lương sau khi kết thúc tháng 12/2026.',
      );
    });

    it('falls back to label when disabledReason is missing or whitespace', () => {
      assert.equal(
        resolveRowActionTooltip({
          label: 'Chốt',
          disabled: true,
          disabledReason: '   ',
        }),
        'Chốt',
      );
      assert.equal(
        resolveRowActionTooltip({
          label: 'Chốt',
          disabled: true,
        }),
        'Chốt',
      );
    });
  });

  describe('canActivateRowAction', () => {
    it('returns true when enabled or disabled is undefined, false when disabled', () => {
      assert.equal(canActivateRowAction({}), true);
      assert.equal(canActivateRowAction({ disabled: false }), true);
      assert.equal(canActivateRowAction({ disabled: true }), false);
    });
  });

  describe('computeTooltipPosition', () => {
    it('places tooltip above trigger when space is available on desktop', () => {
      const pos = computeTooltipPosition({
        triggerRect: { top: 400, bottom: 432, left: 600, right: 632, width: 32, height: 32 },
        tooltipWidth: 100,
        tooltipHeight: 30,
        viewportWidth: 1280,
        viewportHeight: 800,
      });
      assert.equal(pos.placement, 'top');
      assert.equal(pos.top, 362);
      assert.equal(pos.left, 566);
    });

    it('flips tooltip below trigger when near top viewport edge', () => {
      const pos = computeTooltipPosition({
        triggerRect: { top: 20, bottom: 52, left: 600, right: 632, width: 32, height: 32 },
        tooltipWidth: 120,
        tooltipHeight: 32,
        viewportWidth: 1280,
        viewportHeight: 800,
      });
      assert.equal(pos.placement, 'bottom');
      assert.equal(pos.top, 60);
    });

    it('clamps horizontally inside narrow 390px mobile viewport and vertically near bottom edge', () => {
      const rightEdge = computeTooltipPosition({
        triggerRect: { top: 740, bottom: 772, left: 348, right: 380, width: 32, height: 32 },
        tooltipWidth: 180,
        tooltipHeight: 34,
        viewportWidth: 390,
        viewportHeight: 844,
      });
      assert.equal(rightEdge.placement, 'top');
      assert.equal(rightEdge.left, 202);
      assert.equal(rightEdge.top, 698);

      const leftEdge = computeTooltipPosition({
        triggerRect: { top: 740, bottom: 772, left: 4, right: 36, width: 32, height: 32 },
        tooltipWidth: 180,
        tooltipHeight: 34,
        viewportWidth: 390,
        viewportHeight: 844,
      });
      assert.equal(leftEdge.left, 8);
    });
  });
});
