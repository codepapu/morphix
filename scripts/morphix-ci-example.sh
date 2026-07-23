#!/usr/bin/env bash
#
# Morphix v2.0 CI example — drives the Morphix REST API
# (com.morphix.web.rest.MorphixRestResource) from a CI pipeline.
#
# Requires: curl, jq.
#
# Configure before running:
#   export MORPHIX_HOST="http://localhost:8080"
#   export MORPHIX_TOKEN="<OAuth2 bearer token or Basic-auth compatible token>"
#
# All endpoints require a company administrator or omniadmin account
# (see com.morphix.web.util.AdminGuard) — this script assumes MORPHIX_TOKEN
# already carries that identity.
set -euo pipefail

HOST="${MORPHIX_HOST:-http://localhost:8080}"
AUTH="${MORPHIX_TOKEN:-}"

if [[ -z "${AUTH}" ]]; then
	echo "Set MORPHIX_TOKEN before running this script." >&2
	exit 1
fi

_get() {
	curl -fsS -H "Authorization: Bearer ${AUTH}" -H "Accept: application/json" "$@"
}

_post() {
	curl -fsS -X POST -H "Authorization: Bearer ${AUTH}" "$@"
}

echo "== 1. Readiness =="
_get "${HOST}/o/morphix/v1.0/ready" | jq .
echo

echo "== 2. List jobs =="
_get "${HOST}/o/morphix/v1.0/jobs" | jq .
echo

echo "== 3. CI dry-run gate =="
echo "   Fails the pipeline (HTTP 422) if any field is BLOCKED."
if [[ -n "${SERVICE_XML_FILE:-}" ]]; then
	STATUS=$(jq -Rs '{serviceXml: .}' "${SERVICE_XML_FILE}" | \
		curl -sS -o /tmp/morphix-dry-run.json -w "%{http_code}" \
			-X POST -H "Authorization: Bearer ${AUTH}" \
			-H "Content-Type: application/json" \
			"${HOST}/o/morphix/v1.0/ci/dry-run-report" -d @-)

	jq . /tmp/morphix-dry-run.json

	if [[ "${STATUS}" != "200" ]]; then
		echo "Dry-run gate FAILED (HTTP ${STATUS}) — blocked fields present." >&2
		exit 1
	fi

	echo "Dry-run gate PASSED."
else
	echo "   (skipped — set SERVICE_XML_FILE=path/to/service.xml to run this step)"
fi
echo

echo "== 4. Rollback example (destructive — Object entries only) =="
if [[ -n "${ROLLBACK_JOB_ID:-}" ]]; then
	_post "${HOST}/o/morphix/v1.0/jobs/${ROLLBACK_JOB_ID}/rollback" | jq .
else
	echo "   (skipped — set ROLLBACK_JOB_ID=<jobId> to run this step)"
fi
