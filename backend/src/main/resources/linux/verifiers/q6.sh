#!/bin/bash
# Q6: Create a Simple Text File — hidden state verifier.

if grep -iq "john doe" /home/student/student_info.txt 2>/dev/null; then
    echo "CHECK|name|PASS|The student name is present in the file."
else
    echo "CHECK|name|FAIL|File is missing, or the required name is not present."
fi

if grep -iq "linux administrator" /home/student/student_info.txt 2>/dev/null; then
    echo "CHECK|position|PASS|The position is present in the file."
else
    echo "CHECK|position|FAIL|File is missing, or the required position is not present."
fi

if grep -iq "sathyamangalam" /home/student/student_info.txt 2>/dev/null; then
    echo "CHECK|location|PASS|The location is present in the file."
else
    echo "CHECK|location|FAIL|File is missing, or the required location is not present."
fi
