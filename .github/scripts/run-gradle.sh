#!/usr/bin/env bash
# Run a Gradle command with retries.
# Maven Central can answer 429 Too Many Requests from shared GitHub runner IPs.
set -euo pipefail

if [ "$#" -eq 0 ]; then
  echo "Usage: $0 <command> [args...]" >&2
  exit 2
fi

max_attempts="${GRADLE_RETRY_ATTEMPTS:-4}"
delay="${GRADLE_RETRY_DELAY:-30}"
attempt=1

while true; do
  echo "Gradle attempt ${attempt}/${max_attempts}: $*"
  if "$@"; then
    exit 0
  fi

  if [ "$attempt" -ge "$max_attempts" ]; then
    echo "Gradle failed after ${max_attempts} attempts." >&2
    exit 1
  fi

  echo "Gradle failed; retrying in ${delay}s..." >&2
  sleep "$delay"
  attempt=$((attempt + 1))
  delay=$((delay * 2))
done
