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
    'Method Name',
    'Return Type',
    'Parameter Def',
    'Time Limit',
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
    'twoSum',
    'int[]',
    'int[] nums, int target',
    '2.0',
    'Classic hash map lookup problem',
    'nums=[2,7,11,15], target=9',
    '[0,1]',
    'nums[0] + nums[1] = 9',
    'class Solution { ... }',
    'def solve(): pass',
    'int main(){ return 0; }',
    'int main(){ return 0; }',
    'function solve(input) { }',
  ],
};

export const DIFFICULTY_CONFIG = {
  EASY: {
    label: 'Easy',
    color: 'text-green-500',
    bg: 'bg-green-500/10',
    border: 'border-green-500/20',
  },
  MEDIUM: {
    label: 'Medium',
    color: 'text-yellow-500',
    bg: 'bg-yellow-500/10',
    border: 'border-yellow-500/20',
  },
  HARD: {
    label: 'Hard',
    color: 'text-red-500',
    bg: 'bg-red-500/10',
    border: 'border-red-500/20',
  },
};

export const PLATFORM_CONFIG = {
  LEETCODE: { label: 'LeetCode', color: 'text-orange-500', icon: '🟠' },
  HACKERRANK: { label: 'HackerRank', color: 'text-green-600', icon: '🟢' },
  NEETCODE: { label: 'NeetCode', color: 'text-blue-500', icon: '🔵' },
  CUSTOM: { label: 'Custom', color: 'text-gray-500', icon: '⚪' },
};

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
