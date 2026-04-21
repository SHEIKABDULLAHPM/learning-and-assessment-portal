const SUCCESS_STATUS = 'Success';
const ERROR_STATUSES = new Set(['Error', 'Compilation Error', 'Execution Failed']);

export const isExecutionSuccess = (result) => {
  if (!result) return false;
  return result.statusCode === 200 && result.statusDescription === SUCCESS_STATUS;
};

export const isExecutionError = (result) => {
  if (!result) return false;
  return Boolean(result.error) || ERROR_STATUSES.has(result.statusDescription);
};

export const getExecutionStatusColorClass = (result, options = {}) => {
  const { empty = 'text-gray-400' } = options;

  if (!result) return empty;
  if (isExecutionSuccess(result)) return 'text-green-400';
  if (isExecutionError(result)) return 'text-red-400';
  return 'text-yellow-400';
};
