#!/bin/bash
# Q2: File Cleanup and Organization — hidden state verifier.

tmp_count=$(find /home/student/messy -name "*.tmp" 2>/dev/null | wc -l)
if [ "$tmp_count" -eq 2 ]; then
    echo "CHECK|tmp_count|PASS|Exactly two temporary files exist in the messy directory."
else
    echo "CHECK|tmp_count|FAIL|Expected exactly two temporary files in the messy directory."
fi

data_tmp_count=$(find /home/student/messy -name "*.tmp" -type f -size +0c 2>/dev/null | wc -l)
if [ "$data_tmp_count" -eq 1 ]; then
    echo "CHECK|single_tmp_data|PASS|Exactly one temporary file contains data."
else
    echo "CHECK|single_tmp_data|FAIL|Expected exactly one temporary file to contain data."
fi

if [ -f "/home/student/tmp_files.txt" ]; then
    echo "CHECK|tmp_list|PASS|The temporary-files list was created."
else
    echo "CHECK|tmp_list|FAIL|Required temporary-files list was not created."
fi

if [ -f "/home/student/empty_files.txt" ]; then
    echo "CHECK|empty_list|PASS|The empty-files list was created."
else
    echo "CHECK|empty_list|FAIL|Required empty-files list was not created."
fi

if [ -f "/home/student/cleanup_report.txt" ]; then
    echo "CHECK|cleanup_report|PASS|The cleanup report was created."
else
    echo "CHECK|cleanup_report|FAIL|Required cleanup report was not created."
fi
