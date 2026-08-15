#!/bin/bash
# Q8: File Search Operations — hidden state verifier.

txt_count=$(find /home/student/search -name "*.txt" -type f 2>/dev/null | wc -l)
if [ "$txt_count" -ge 4 ]; then
    echo "CHECK|txt_count|PASS|At least four text files exist in the search directory."
else
    echo "CHECK|txt_count|FAIL|Expected at least four text files in the search directory."
fi

large_count=$(find /home/student/search -name "*.txt" -type f -size +50c 2>/dev/null | wc -l)
if [ "$large_count" -ge 1 ]; then
    echo "CHECK|large_file|PASS|A text file larger than 50 bytes exists in the search directory."
else
    echo "CHECK|large_file|FAIL|Required large text file (over 50 bytes) was not found."
fi

for file in txt_files.txt large_files.txt recent_files.txt; do
    if [ -f "/home/student/$file" ]; then
        echo "CHECK|$file|PASS|Search results were saved."
    else
        echo "CHECK|$file|FAIL|Required search results file was not created."
    fi
done
