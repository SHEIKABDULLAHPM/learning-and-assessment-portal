#!/bin/bash
# Q3: Permission Management — hidden state verifier.

perm1=$(stat -c "%a" /home/student/permissions/script1.sh 2>/dev/null)
if [ "$perm1" = "755" ]; then
    echo "CHECK|script_mode|PASS|script1.sh has the required permissions (755)."
else
    echo "CHECK|script_mode|FAIL|script1.sh does not have the required permissions (755)."
fi

perm2=$(stat -c "%a" /home/student/permissions/data.txt 2>/dev/null)
if [ "$perm2" = "444" ]; then
    echo "CHECK|data_mode|PASS|data.txt has the required read-only permissions (444)."
else
    echo "CHECK|data_mode|FAIL|data.txt does not have the required read-only permissions (444)."
fi

if [ -f "/home/student/permission_details.txt" ]; then
    echo "CHECK|permission_details|PASS|Permission details were saved."
else
    echo "CHECK|permission_details|FAIL|Required permission details file was not created."
fi
