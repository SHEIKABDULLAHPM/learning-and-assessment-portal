#!/bin/bash
# Q10: Environment Variable Inspection — hidden state verifier.
# Content-based checks: any command that produces the correct value passes.

if [ "$(cat /home/student/home_output.txt 2>/dev/null)" = "$HOME" ]; then
    echo "CHECK|home|PASS|The HOME environment variable was saved correctly."
else
    echo "CHECK|home|FAIL|HOME output file is missing, or its contents do not match the required value."
fi

if [ "$(cat /home/student/path_output.txt 2>/dev/null)" = "$PATH" ]; then
    echo "CHECK|path|PASS|The PATH environment variable was saved correctly."
else
    echo "CHECK|path|FAIL|PATH output file is missing, or its contents do not match the required value."
fi

if [ "$(cat /home/student/current_shell_output.txt 2>/dev/null)" = "$SHELL" ]; then
    echo "CHECK|shell|PASS|The current shell was saved correctly."
else
    echo "CHECK|shell|FAIL|Shell output file is missing, or its contents do not match the required value."
fi
