#!/bin/bash
# Q9: Log File Analysis — hidden state verifier.
# Line count is accepted from any syntax (wc -l < file, wc -l file, cat | wc -l):
# the first integer in the saved file must equal the actual line count.

if [ -s "/home/student/first_errors.txt" ]; then
    echo "CHECK|first_errors|PASS|The first log lines were saved."
else
    echo "CHECK|first_errors|FAIL|Required first-lines file was not created."
fi

if [ -s "/home/student/last_errors.txt" ]; then
    echo "CHECK|last_errors|PASS|The last log lines were saved."
else
    echo "CHECK|last_errors|FAIL|Required last-lines file was not created."
fi

actual=$(wc -l < /home/student/logs/error.log 2>/dev/null | tr -d ' ')
saved=$(head -n1 /home/student/line_count.txt 2>/dev/null)
saved_num=$(echo "$saved" | sed -E 's/^[[:space:]]*([0-9]+).*/\1/' | tr -cd '0-9')
if [ -n "$saved_num" ] && [ "$saved_num" = "$actual" ]; then
    echo "CHECK|line_count|PASS|The total line count was saved correctly."
else
    echo "CHECK|line_count|FAIL|Line count file is missing, or its contents do not match the required value."
fi
