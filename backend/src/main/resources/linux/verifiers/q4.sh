#!/bin/bash
# Q4: Display Current User Information — hidden state verifier.

for pair in \
    "current_user.txt|The current username was saved." \
    "current_dir.txt|The current working directory was saved." \
    "current_time.txt|The current date and time were saved."; do
    file=${pair%%|*}
    label=${pair#*|}
    if [ -s "/home/student/$file" ]; then
        echo "CHECK|$file|PASS|$label"
    else
        echo "CHECK|$file|FAIL|Required output file was not created."
    fi
done
