import api from '../../lib/axios';

/**
 * Practice Problems API Service – standalone (not course-specific)
 */

export const getPracticeProblems = async () => {
  const response = await api.get('/practice-problems');
  return response.data;
};

export const getPracticeProblem = async (problemId) => {
  const response = await api.get(`/practice-problems/${problemId}`);
  return response.data;
};

export const createPracticeProblem = async (problem) => {
  const response = await api.post('/practice-problems', problem);
  return response.data;
};

export const updatePracticeProblem = async (problemId, problem) => {
  const response = await api.put(`/practice-problems/${problemId}`, problem);
  return response.data;
};

export const deletePracticeProblem = async (problemId) => {
  const response = await api.delete(`/practice-problems/${problemId}`);
  return response.data;
};

export const uploadPracticeProblemsCsv = async (file) => {
  const formData = new FormData();
  formData.append('file', file);
  const response = await api.post('/practice-problems/upload-csv', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });
  return response.data;
};

export const downloadPracticeQuestionTemplate = async () => {
  const response = await api.get('/practice-problems/template-csv', {
    responseType: 'blob',
  });

  const blob = new Blob([response.data], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = 'practice_questions_template.csv';
  link.click();
  URL.revokeObjectURL(url);
};

export const PRACTICE_QUESTION_SAMPLE_PREVIEW = {
  headers: [
    'Title',
    'Difficulty',
    'Platform',
    'Problem URL',
    'Description',
    'Tags',
    'Constraints',
    'Sample Input',
    'Expected Output',
    'Examples',
    'Example 1 Input',
    'Example 1 Output',
    'Example 1 Explanation',
    'Starter Code Java',
    'Starter Code Python',
    'Starter Code Cpp',
    'Starter Code C',
    'Starter Code JavaScript',
  ],
  row: [
    'Two Sum',
    'EASY',
    'LEETCODE',
    'https://leetcode.com/problems/two-sum/',
    'Given nums and target, return two indices',
    'Array, Hash Table',
    '2 <= nums.length <= 10^4',
    '4\\n2 7 11 15\\n9',
    '0 1',
    'Classic hash map lookup problem',
    'nums=[2,7,11,15], target=9',
    '[0,1]',
    'nums[0] + nums[1] = 9',
    'public class Main { ... }',
    'def solve(): pass',
    'int main(){ return 0; }',
    'int main(){ return 0; }',
    'function solve(input) { }',
  ],
};

/**
 * Difficulty color mapping
 */
export const DIFFICULTY_CONFIG = {
  EASY: { label: 'Easy', color: 'text-green-500', bg: 'bg-green-500/10', border: 'border-green-500/20' },
  MEDIUM: { label: 'Medium', color: 'text-yellow-500', bg: 'bg-yellow-500/10', border: 'border-yellow-500/20' },
  HARD: { label: 'Hard', color: 'text-red-500', bg: 'bg-red-500/10', border: 'border-red-500/20' },
};

/**
 * Platform configuration
 */
export const PLATFORM_CONFIG = {
  LEETCODE: { label: 'LeetCode', color: 'text-orange-500', icon: '🟠' },
  HACKERRANK: { label: 'HackerRank', color: 'text-green-600', icon: '🟢' },
  NEETCODE: { label: 'NeetCode', color: 'text-blue-500', icon: '🔵' },
  CUSTOM: { label: 'Custom', color: 'text-gray-500', icon: '⚪' },
};

/**
 * Default starter code templates per language
 */
export const DEFAULT_STARTER_CODE = {
  java: `import java.util.*;

public class Main {
    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        // Read input and solve the problem
        
    }
}`,
  python: `# Read input and solve the problem

`,
  cpp: `#include <bits/stdc++.h>
using namespace std;

int main() {
    // Read input and solve the problem
    
    return 0;
}`,
  c: `#include <stdio.h>

int main() {
    // Read input and solve the problem
    
    return 0;
}`,
  javascript: `// Read input and solve the problem
const readline = require('readline');
const rl = readline.createInterface({ input: process.stdin });
const lines = [];
rl.on('line', (line) => lines.push(line));
rl.on('close', () => {
    // Solve the problem
    
});`,
};
