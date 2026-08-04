#!/bin/bash
set -e

echo "============================================"
echo "  Learning Assessment Portal - Load Tests"
echo "============================================"
echo ""

BASE_URL="${BASE_URL:-http://localhost:8081/assessment/api}"
AI_URL="${AI_URL:-http://localhost:5000}"

echo "Base URL: $BASE_URL"
echo "AI Engine URL: $AI_URL"
echo ""

echo "--- Pre-flight Checks ---"
echo -n "Backend health: "
curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/actuator/health" 2>/dev/null && echo " OK" || echo " FAILED"
echo -n "AI Engine health: "
curl -s -o /dev/null -w "%{http_code}" "$AI_URL/health" 2>/dev/null && echo " OK" || echo " FAILED (AI engine may not be running)"
echo ""

echo "--- Test 1: Concurrent Logins (10 users) ---"
echo "Testing 10 concurrent student logins..."
for i in $(seq 1 10); do
  curl -s -X POST "$BASE_URL/auth/login" \
    -H "Content-Type: application/json" \
    -d "{\"email\":\"student${i}@test.com\",\"password\":\"Student123\"}" \
    -o "/tmp/login_${i}.json" -w "User ${i}: %{http_code} (%{time_total}s)\n" &
done
wait
echo ""

echo "--- Test 2: Concurrent Assessment Starts (10 users) ---"
echo "Testing 10 concurrent assessment starts..."
for i in $(seq 1 10); do
  TOKEN=$(cat "/tmp/login_${i}.json" 2>/dev/null | grep -o '"token":"[^"]*"' | cut -d'"' -f4 || echo "")
  if [ -n "$TOKEN" ]; then
    curl -s -X POST "$BASE_URL/assessments/1/start" \
      -H "Authorization: Bearer $TOKEN" \
      -o "/tmp/start_${i}.json" -w "User ${i}: %{http_code} (%{time_total}s)\n" &
  fi
done
wait
echo ""

echo "--- Test 3: Concurrent Code Submissions (20 submissions) ---"
echo "Testing 20 concurrent code submissions..."
for i in $(seq 1 20); do
  USER_ID=$(( (i % 10) + 1 ))
  TOKEN=$(cat "/tmp/login_${USER_ID}.json" 2>/dev/null | grep -o '"token":"[^"]*"' | cut -d'"' -f4 || echo "")
  if [ -n "$TOKEN" ]; then
    curl -s -X POST "$BASE_URL/assessments/1/submit" \
      -H "Authorization: Bearer $TOKEN" \
      -H "Content-Type: application/json" \
      -d "{\"questionId\":\"question-$((RANDOM % 5 + 1))\",\"sourceCode\":\"public class Solution { public int solve(int a, int b) { return a + b; } }\",\"language\":\"java\"}" \
      -o "/tmp/submit_${i}.json" -w "Submit ${i}: %{http_code} (%{time_total}s)\n" &
  fi
done
wait
echo ""

echo "--- Test 4: Concurrent Heartbeats (30 heartbeats) ---"
echo "Testing 30 concurrent heartbeat requests..."
for i in $(seq 1 30); do
  USER_ID=$(( (i % 10) + 1 ))
  TOKEN=$(cat "/tmp/login_${USER_ID}.json" 2>/dev/null | grep -o '"token":"[^"]*"' | cut -d'"' -f4 || echo "")
  if [ -n "$TOKEN" ]; then
    curl -s -X POST "$BASE_URL/proctoring/session/test-session-$USER_ID/heartbeat" \
      -H "Authorization: Bearer $TOKEN" \
      -H "Content-Type: application/json" \
      -d "{\"clientTimestamp\":$(date +%s),\"deviceState\":\"active\",\"networkState\":\"connected\"}" \
      -o "/tmp/hb_${i}.json" -w "HB ${i}: %{http_code} (%{time_total}s)\n" &
  fi
done
wait
echo ""

echo "--- Test 5: API Response Time Percentiles ---"
echo "Running 100 sequential requests to measure latency..."
TIMES=""
for i in $(seq 1 100); do
  TOKEN=$(cat "/tmp/login_1.json" 2>/dev/null | grep -o '"token":"[^"]*"' | cut -d'"' -f4 || echo "")
  if [ -n "$TOKEN" ]; then
    TIME=$(curl -s -o /dev/null -w "%{time_total}" "$BASE_URL/assessments/1" -H "Authorization: Bearer $TOKEN")
    TIMES="$TIMES $TIME"
  fi
done

SORTED=$(echo $TIMES | tr ' ' '\n' | sort -n)
COUNT=$(echo $SORTED | wc -w)
P50=$(echo "$SORTED" | sed -n "$((COUNT / 2))p")
P95=$(echo "$SORTED" | sed -n "$((COUNT * 95 / 100))p")
P99=$(echo "$SORTED" | sed -n "$((COUNT * 99 / 100))p")
AVG=$(echo "$TIMES" | tr ' ' '\n' | awk '{sum+=$1; n++} END {print sum/n}')
MIN=$(echo "$TIMES" | tr ' ' '\n' | sort -n | head -1)
MAX=$(echo "$TIMES" | tr ' ' '\n' | sort -n | tail -1)

echo "Response Time Percentiles (seconds):"
echo "  Min:  $MIN"
echo "  Avg:  $AVG"
echo "  P50:  $P50"
echo "  P95:  $P95"
echo "  P99:  $P99"
echo "  Max:  $MAX"
echo ""

echo "--- Test 6: Concurrent Assessment Finishes (10 users) ---"
echo "Testing 10 concurrent assessment finishes..."
for i in $(seq 1 10); do
  TOKEN=$(cat "/tmp/login_${i}.json" 2>/dev/null | grep -o '"token":"[^"]*"' | cut -d'"' -f4 || echo "")
  if [ -n "$TOKEN" ]; then
    curl -s -X POST "$BASE_URL/assessments/1/finish?userId=$i" \
      -H "Authorization: Bearer $TOKEN" \
      -o "/tmp/finish_${i}.json" -w "Finish ${i}: %{http_code} (%{time_total}s)\n" &
  fi
done
wait
echo ""

echo "============================================"
echo "  Load Tests Complete"
echo "============================================"

rm -f /tmp/login_*.json /tmp/start_*.json /tmp/submit_*.json /tmp/hb_*.json /tmp/finish_*.json