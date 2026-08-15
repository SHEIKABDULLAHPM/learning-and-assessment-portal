#!/bin/bash
# Q7: Display Basic User Account Information — hidden state verifier.

if [ -s "/home/student/my_username.txt" ]; then
    echo "CHECK|username|PASS|The current username was saved."
else
    echo "CHECK|username|FAIL|Required username file was not created."
fi

if [ -s "/home/student/my_uid.txt" ]; then
    echo "CHECK|uid|PASS|The user ID (UID) was saved."
else
    echo "CHECK|uid|FAIL|Required UID file was not created."
fi

if [ -s "/home/student/my_gid.txt" ]; then
    echo "CHECK|gid|PASS|The primary group ID (GID) was saved."
else
    echo "CHECK|gid|FAIL|Required GID file was not created."
fi

if grep -iq "user information" /home/student/user_info_summary.txt 2>/dev/null; then
    echo "CHECK|summary|PASS|Summary file was created with the required content."
else
    echo "CHECK|summary|FAIL|Summary file is missing, or its contents do not match the required value."
fi
