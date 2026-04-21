export const isAiProctoringEnabled = (policy) => policy?.aiProctoring !== false;

export const resolveProctoringMode = (policy) => ({
  aiProctoringEnabled: isAiProctoringEnabled(policy),
});
