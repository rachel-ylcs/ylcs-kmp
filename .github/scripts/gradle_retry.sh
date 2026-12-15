#!/usr/bin/env bash
# Run a Gradle command and retry it up to twice when the build failed while fetching
# dependencies over the network. Every other failure fails the step immediately.
#
# Usage: bash .github/scripts/gradle_retry.sh ./gradlew <tasks...>
#
# Environment:
#   GRADLE_RETRY_LOG    Build log captured for classification (default: build/gradle-retry.log).
#                       Gradle output is still streamed to the step console.
#   GRADLE_RETRY_DELAY  Seconds to wait before each retry (default: 30).
#   GRADLE_RETRY_RATE_LIMIT_DELAY
#                       Seconds to wait after HTTP 429 (default: 90, or the
#                       explicitly configured GRADLE_RETRY_DELAY).

set -uo pipefail

if [[ $# -eq 0 ]]; then
  echo 'gradle_retry.sh expects the command to run, for example: ./gradlew build' >&2
  exit 2
fi

log="${GRADLE_RETRY_LOG:-build/gradle-retry.log}"
max_attempts=3
mkdir -p "$(dirname "$log")"

# Match the status emitted by Gradle or a repository downloader, or a transport
# failure. Gradle's GET/HEAD and download summaries can also wrap permanent errors.
http_prefix='(Received status code |Server returned HTTP response code: |Source download returned HTTP |(Cannot download |Cannot read checksum from ).*[(]HTTP |The requested URL returned error: |curl: [(]22[)].*returned error: )'
http_failure="${http_prefix}(408|429|500|502|503|504)([^0-9]|$)"
transport_failure='Read timed out|Connect timed out|Connection (reset|refused|timed out)|Remote host terminated the handshake|UnknownHostException|NoRouteToHostException|SocketTimeoutException|Http(Connect)?TimeoutException|Could not resolve host:|Temporary failure in name resolution|HTTP/1[.]1 header parser received no bytes|Premature end of (Content-Length delimited|chunk coded) message body|early EOF|unexpected end of stream|Remote host closed'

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

for ((attempt_number = 1; attempt_number <= max_attempts; attempt_number++)); do
  attempt "(attempt ${attempt_number})" "$@"
  status=$?
  if [[ "$status" -eq 0 ]]; then
    if ((attempt_number > 1)); then
      echo '::notice::The retried Gradle command passed.'
    fi
    exit 0
  fi

  if ! grep -Eqi "$http_failure|$transport_failure" "$log"; then
    echo '::error::Gradle failed without a transient network signature; not retrying.'
    exit "$status"
  fi
  if ((attempt_number == max_attempts)); then
    echo "::error::Gradle still fails after $((max_attempts - 1)) network retries."
    exit "$status"
  fi

  delay="${GRADLE_RETRY_DELAY:-30}"
  if grep -Eqi "${http_prefix}429([^0-9]|$)" "$log"; then
    delay="${GRADLE_RETRY_RATE_LIMIT_DELAY:-${GRADLE_RETRY_DELAY:-90}}"
  fi

  echo "::warning::Gradle failed while downloading dependencies over the network. Retry ${attempt_number}/$((max_attempts - 1)) in ${delay}s."
  sleep "$delay"
done
