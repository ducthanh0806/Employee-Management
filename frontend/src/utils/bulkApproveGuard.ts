export const MAX_BULK_APPROVE_COUNT = 100;

export interface BulkApproveGuardState {
  isEmpty: boolean;
  exceedsLimit: boolean;
  canSubmit: boolean;
  maxCount: number;
}

/** Evaluates selection-count constraints for bulk leave approval. */
export function getBulkApproveGuardState(
  selectedCount: number,
  maxCount: number = MAX_BULK_APPROVE_COUNT,
): BulkApproveGuardState {
  const normalizedMax = maxCount > 0 ? Math.floor(maxCount) : MAX_BULK_APPROVE_COUNT;
  const isEmpty = selectedCount <= 0;
  const exceedsLimit = selectedCount > normalizedMax;
  return {
    isEmpty,
    exceedsLimit,
    canSubmit: !isEmpty && !exceedsLimit,
    maxCount: normalizedMax,
  };
}
