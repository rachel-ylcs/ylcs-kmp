#!/usr/bin/env bash
# Run a Gradle command and retry it up to twice on transient download failures
# or when a missing plugin marker or dependency is available in a public repository.
#
# Usage: bash .github/scripts/gradle_retry.sh ./gradlew <tasks...>
#
# Environment:
#   GRADLE_RETRY_LOG    Full build log captured for classification (default: build/gradle-retry.log).
#                       The console omits Dokka unresolved-link warnings.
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
retry_args=()
mkdir -p "$(dirname "$log")"

# Match the status emitted by Gradle or a repository downloader, or a transport
# failure. Gradle's GET/HEAD and download summaries can also wrap permanent errors.
http_prefix='(Received status code |Server returned HTTP response code: |Source download returned HTTP |(Cannot download |Cannot read checksum from ).*[(]HTTP |The requested URL returned error: |curl: [(]22[)].*returned error: )'
http_failure="${http_prefix}(408|429|500|502|503|504)([^0-9]|$)"
transport_failure='Read timed out|Connect timed out|Connection (reset|refused|timed out)|Remote host terminated the handshake|UnknownHostException|NoRouteToHostException|SocketTimeoutException|Http(Connect)?TimeoutException|Could not resolve host:|Temporary failure in name resolution|HTTP/1[.]1 header parser received no bytes|Premature end of (Content-Length delimited|chunk coded) message body|early EOF|unexpected end of stream|Remote host closed'

retry_missing_plugin() {
  local marker group artifact version path repository url code
  local retryable=1
  marker_available=false
  grep -Eq '^Plugin \[.*\] was not found in any of the following sources[.:]' "$log" || return 1
  marker=$(sed -nE "s/.*could not resolve plugin artifact '([A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+:[A-Za-z0-9_.+-]+)'.*/\1/p" "$log")
  [[ -n "$marker" ]] || return 1
  IFS=: read -r group artifact version <<< "$marker"
  path="${group//./\/}/$artifact/$version/$artifact-$version.pom"

  # Only check public repositories Gradle actually searched. A 404/410 is
  # evidence of absence there, while a timeout or server error is inconclusive.
  while IFS= read -r repository; do
    case "$repository" in
      MavenRepo) url=https://repo.maven.apache.org/maven2 ;;
      Google) url=https://dl.google.com/dl/android/maven2 ;;
      'Gradle Central Plugin Repository') url=https://plugins.gradle.org/m2 ;;
      *) continue ;;
    esac
    code=$(curl -q --silent --location --connect-timeout 5 --max-time 10 --output /dev/null --write-out '%{http_code}' "$url/$path") || code=000
    echo "Gradle plugin marker $group:$artifact:$version in $repository: HTTP $code"
    case "$code" in
      200) marker_available=true; return 0 ;;
      000|408|429|500|502|503|504) retryable=0 ;;
    esac
  done < <(sed -nE 's/\r$//; s/^[[:space:]]+(MavenRepo|Google|Gradle Central Plugin Repository)[[:space:]]*$/\1/p' "$log" | sort -u)
  return "$retryable"
}

retry_missing_maven_dependency() {
  local group artifact version url code
  while IFS=: read -r group artifact version; do
    url="https://repo.maven.apache.org/maven2/${group//./\/}/$artifact/$version/$artifact-$version.pom"
    grep -Fq -- "$url" "$log" || continue
    code=$(curl -q --silent --connect-timeout 5 --max-time 10 --output /dev/null --write-out '%{http_code}' "$url") || code=000
    echo "Gradle dependency $group:$artifact:$version in Maven Central: HTTP $code"
    [[ "$code" == 200 ]] && return 0
  done < <(sed -nE 's/.*Could not find ([A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+:[A-Za-z0-9_.+-]+)\.[[:space:]]*$/\1/p' "$log" | sort -u)
  return 1
}

attempt() {
  local label="$1"
  shift
  echo "::group::Gradle $label"
  # Capture the full log before filtering the console stream.
  "$@" 2>&1 | tee "$log" | awk '
    /^w: \[[^]]*:dokka[^]]*\] Couldn\047t resolve link:/ { next }
    { print; fflush() }
  '
  local status=$?
  echo '::endgroup::'
  return "$status"
}

for ((attempt_number = 1; attempt_number <= max_attempts; attempt_number++)); do
  # Bash 3.2 on macOS considers an empty array unset under nounset.
  attempt "(attempt ${attempt_number})" "$@" ${retry_args[@]+"${retry_args[@]}"}
  status=$?
  retry_args=()
  if [[ "$status" -eq 0 ]]; then
    if ((attempt_number > 1)); then
      echo '::notice::The retried Gradle command passed.'
    fi
    exit 0
  fi

  if ((attempt_number == max_attempts)); then
    echo "::error::Gradle still fails after $((max_attempts - 1)) retries."
    exit "$status"
  fi
  if grep -Eqi "$http_failure|$transport_failure" "$log"; then
    reason='Gradle reported a transient download failure.'
  elif retry_missing_plugin; then
    reason='Gradle could not resolve a plugin marker that is published or could not be checked because of a network failure.'
    if [[ "$marker_available" == true ]]; then
      # A published marker can still have a cached missing entry after a failed resolve.
      retry_args=(--refresh-dependencies)
    fi
  elif retry_missing_maven_dependency; then
    reason='Gradle could not resolve a dependency whose POM is available in Maven Central.'
    retry_args=(--refresh-dependencies)
  else
    echo '::error::Gradle failure did not qualify for a retry.'
    exit "$status"
  fi
  delay="${GRADLE_RETRY_DELAY:-30}"
  if grep -Eqi "${http_prefix}429([^0-9]|$)" "$log"; then
    delay="${GRADLE_RETRY_RATE_LIMIT_DELAY:-${GRADLE_RETRY_DELAY:-90}}"
  fi

  echo "::warning::$reason Retry ${attempt_number}/$((max_attempts - 1)) in ${delay}s."
  sleep "$delay"
done
