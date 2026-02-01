#!/bin/bash

# Base URL
BASE_URL="http://localhost:8080"

echo "1. Testing URL Shortening..."
RESPONSE=$(curl -s -X POST -H "Content-Type: application/json" -d '{"url":"https://www.google.com"}' $BASE_URL/api/shorten)
echo "Response: $RESPONSE"

# Extract shortKey using grep/sed (simple parsing)
SHORT_KEY=$(echo $RESPONSE | sed -n 's/.*"shortKey":"\([^"]*\)".*/\1/p')

if [ -z "$SHORT_KEY" ]; then
  echo "Failed to get shortKey"
  exit 1
fi

echo "Short Key received: $SHORT_KEY"

echo ""
echo "2. Testing Redirection (Header Check)..."
curl -v "$BASE_URL/$SHORT_KEY" 2>&1 | grep "< Location"

echo ""
echo "Test Complete."
