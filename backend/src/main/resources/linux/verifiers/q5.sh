#!/bin/bash
# Q5: Display User Resource Limits — hidden state verifier.

if [ -s "/home/student/user_limits.txt" ]; then
    echo "CHECK|user_limits|PASS|Current user limits were saved."
else
    echo "CHECK|user_limits|FAIL|Required user limits file was not created."
fi

if [ -s "/home/student/file_limits.txt" ]; then
    echo "CHECK|file_limits|PASS|File size limits were saved."
else
    echo "CHECK|file_limits|FAIL|Required file size limits file was not created."
fi

if [ -s "/home/student/process_limits.txt" ]; then
    echo "CHECK|process_limits|PASS|Maximum process limits were saved."
else
    echo "CHECK|process_limits|FAIL|Required process limits file was not created."
fi

if grep -iq "user limits" /home/student/limits_summary.txt 2>/dev/null; then
    echo "CHECK|limits_summary|PASS|Limits summary was created with the required content."
else
    echo "CHECK|limits_summary|FAIL|Limits summary is missing, or its contents do not match the required value."
fi
