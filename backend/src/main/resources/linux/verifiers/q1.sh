#!/bin/bash
# Q1: Copy Files Between Directories — hidden state verifier.
# Prints structured CHECK|id|PASS|FAIL|message lines; never reveals expected values.

if [ -f "/home/student/backup/system.conf" ]; then
    echo "CHECK|backup_file|PASS|Configuration file was copied to the backup directory."
else
    echo "CHECK|backup_file|FAIL|Required configuration file was not found in the backup directory."
fi

status_file=$(ls /home/student/*status*.txt 2>/dev/null | head -n1)
if [ -n "$status_file" ] && grep -iq "copy" "$status_file" && grep -iq "success" "$status_file"; then
    echo "CHECK|status_file|PASS|Verification file was created with the required confirmation text."
else
    echo "CHECK|status_file|FAIL|Verification file is missing, or its contents do not match the required value."
fi
