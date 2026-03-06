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
