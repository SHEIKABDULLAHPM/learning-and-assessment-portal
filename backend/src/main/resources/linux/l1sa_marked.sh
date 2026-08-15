#!/bin/bash

echo "🔍 Linux Level 1 - Auto Evaluation"
echo "--------------------------------------"

score=0
total=10

# Q1
echo "Q1 Checking..."
if [ -f "/home/student/backup/system.conf" ] && \
   ls /home/student/*status*.txt &>/dev/null; then
    file=$(ls /home/student/*status*.txt 2>/dev/null | head -n1)
    if grep -iq "copy" "$file" && grep -iq "success" "$file"; then
        echo "✅ Q1 Passed"
        ((score++))
    else
        echo "⚠️ Q1 Partial (status content issue)"
    fi
else
    echo "❌ Q1 Failed"
fi

# Q2
echo "Q2 Checking..."
tmp_count=$(find /home/student/messy -name "*.tmp" 2>/dev/null | wc -l)

if [ "$tmp_count" -eq 2 ] && \
   [ -f "/home/student/tmp_files.txt" ] && \
   [ -f "/home/student/empty_files.txt" ] && \
   [ -f "/home/student/cleanup_report.txt" ]; then
    echo "✅ Q2 Passed"
    ((score++))
else
    echo "❌ Q2 Failed"
fi

# Q3
echo "Q3 Checking..."
perm1=$(stat -c "%a" /home/student/permissions/script1.sh 2>/dev/null)
perm2=$(stat -c "%a" /home/student/permissions/data.txt 2>/dev/null)

if [[ "$perm1" == "755" && "$perm2" == "444" ]] && \
   [ -f "/home/student/permission_details.txt" ]; then
    echo "✅ Q3 Passed"
    ((score++))
else
    echo "❌ Q3 Failed"
fi

# Q4
echo "Q4 Checking..."
if [ -s "/home/student/current_user.txt" ] && \
   [ -s "/home/student/current_dir.txt" ] && \
   [ -s "/home/student/current_time.txt" ]; then
    echo "✅ Q4 Passed"
    ((score++))
else
    echo "❌ Q4 Failed"
fi

# Q5
echo "Q5 Checking..."
if [ -s "/home/student/user_limits.txt" ] && \
   [ -s "/home/student/file_limits.txt" ] && \
   [ -s "/home/student/process_limits.txt" ] && \
   grep -iq "user limits" /home/student/limits_summary.txt 2>/dev/null; then
    echo "✅ Q5 Passed"
    ((score++))
else
    echo "❌ Q5 Failed"
fi

# Q6
echo "Q6 Checking..."
if grep -iq "john doe" /home/student/student_info.txt 2>/dev/null && \
   grep -iq "linux administrator" /home/student/student_info.txt 2>/dev/null && \
   grep -iq "sathyamangalam" /home/student/student_info.txt 2>/dev/null; then
    echo "✅ Q6 Passed"
    ((score++))
else
    echo "❌ Q6 Failed"
fi

# Q7
echo "Q7 Checking..."
if [ -s "/home/student/my_username.txt" ] && \
   [ -s "/home/student/my_uid.txt" ] && \
   [ -s "/home/student/my_gid.txt" ] && \
   grep -iq "user information" /home/student/user_info_summary.txt 2>/dev/null; then
    echo "✅ Q7 Passed"
    ((score++))
else
    echo "❌ Q7 Failed"
fi

# Q8
echo "Q8 Checking..."
txt_count=$(find /home/student/search -name "*.txt" 2>/dev/null | wc -l)

if [ "$txt_count" -ge 4 ] && \
   [ -f "/home/student/txt_files.txt" ] && \
   [ -f "/home/student/large_files.txt" ] && \
   [ -f "/home/student/recent_files.txt" ]; then
    echo "✅ Q8 Passed"
    ((score++))
else
    echo "❌ Q8 Failed"
fi

# Q9
echo "Q9 Checking..."
if [ -s "/home/student/first_errors.txt" ] && \
   [ -s "/home/student/last_errors.txt" ] && \
   [[ $(cat /home/student/line_count.txt 2>/dev/null) =~ ^[0-9]+$ ]]; then
    echo "✅ Q9 Passed"
    ((score++))
else
    echo "❌ Q9 Failed"
fi

# Q10
echo "Q10 Checking..."
if [ -s "/home/student/home_output.txt" ] && \
   [ -s "/home/student/path_output.txt" ] && \
   [ -s "/home/student/current_shell_output.txt" ]; then
    echo "✅ Q10 Passed"
    ((score++))
else
    echo "❌ Q10 Failed"
fi

# FINAL
echo "--------------------------------------"
echo "🎯 Final Score: $score / $total"

if [ "$score" -ge 8 ]; then
    echo "🏆 Result: PASS"
else
    echo "⚠️ Result: NEED IMPROVEMENT"
fi
