#!/usr/bin/env bash
# Run a Gradle command and retry it once when the build failed while fetching
# dependencies over the network. Every other failure fails the step immediately.
#
# Usage: bash .github/scripts/gradle_retry.sh ./gradlew <tasks...>
#
# Environment:
#   GRADLE_RETRY_LOG    Build log captured for classification (default: build/gradle-retry.log).
#                       Gradle output is still streamed to the step console.
#   GRADLE_RETRY_DELAY  Seconds to wait before the retry (default: 30).

set -uo pipefail

if [[ $# -eq 0 ]]; then
  echo 'gradle_retry.sh expects the command to run, for example: ./gradlew build' >&2
  exit 2
fi

log="${GRADLE_RETRY_LOG:-build/gradle-retry.log}"
delay="${GRADLE_RETRY_DELAY:-30}"
mkdir -p "$(dirname "$log")"

# Transport and dependency-download failures only. Compilation errors, failing tests,
# configuration errors and missing artifacts (404) deliberately do not match, so those
# builds still fail on the first attempt instead of wasting a second one.
# "Could not get resource" is intentionally absent: Gradle also prints it for 404s.
signature="Could not (GET|HEAD) '|Could not download |Received status code (408|429|500|502|503|504) from server|Server returned HTTP response code: (408|429|5[0-9][0-9])|Read timed out|Connect timed out|Connection reset|Connection refused|Connection timed out|Remote host terminated the handshake|UnknownHostException|NoRouteToHostException|SocketTimeoutException|SocketException|SSLHandshakeException|SSLException|Premature end of file|early EOF|EOFException|unexpected end of stream|Remote host closed|TLS handshake"

attempt() {
  local label="$1"
  shift
  echo "::group::Gradle $label"
  # pipefail makes the pipeline report the Gradle status, not that of tee.
  "$@" 2>&1 | tee "$log"
  local status=$?
  echo '::endgroup::'
  return "$status"
}

attempt '(attempt 1)' "$@"
status=$?

if [[ "$status" -ne 0 ]]; then
  if ! grep -Eqi "$signature" "$log"; then
    echo '::error::Gradle failed without a transient network signature; not retrying.'
    exit "$status"
  fi

  echo "::warning::Gradle failed while downloading dependencies over the network. Retrying once in ${delay}s."
  sleep "$delay"

  attempt '(attempt 2)' "$@"
  status=$?
  if [[ "$status" -eq 0 ]]; then
    echo '::notice::The retried Gradle command passed.'
    exit 0
  fi
  echo '::error::Gradle still fails after one network retry.'
fi

exit "$status"
