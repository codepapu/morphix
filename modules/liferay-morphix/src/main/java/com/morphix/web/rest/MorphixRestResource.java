package com.morphix.web.rest;

import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.util.Validator;

import com.morphix.web.analyze.AnalyzeService;
import com.morphix.web.analyze.DryRunReport;
import com.morphix.web.analyze.EntityMigrationPlan;
import com.morphix.web.analyze.MigrationPlan;
import com.morphix.web.discover.ServiceXmlDiscovery;
import com.morphix.web.discover.ServiceXmlParser;
import com.morphix.web.execute.MorphixJob;
import com.morphix.web.execute.MorphixJobStore;
import com.morphix.web.execute.RollbackReport;
import com.morphix.web.execute.RollbackService;
import com.morphix.web.util.AdminGuard;
import com.morphix.web.util.MorphixReadiness;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.nio.charset.StandardCharsets;

import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * Morphix v2.0 REST API — company-admin only (checked with {@link
 * AdminGuard}, same guard the portlet actions use). All endpoints live
 * under {@code /o/morphix/v1.0} once the JAX-RS whiteboard is active.
 *
 * <p>This is an honest MVP: it does <strong>not</strong> depend on a
 * portlet session, so it can only operate on data that already has a
 * server-side home — persisted {@link MorphixJob}s, or a service.xml
 * payload sent directly in the request. There is no REST endpoint to
 * read/write the interactive Analyze session plan; use the portlet for
 * that.</p>
 */
@Component(service = MorphixRestResource.class)
@Path("/")
public class MorphixRestResource {

	/**
	 * GET /v1.0/ready — readiness snapshot (DB connectivity, Objects API
	 * availability, open job count). Same data as the Overview tab.
	 */
	@GET
	@Path("/v1.0/ready")
	@Produces(MediaType.APPLICATION_JSON)
	public Response ready() {
		Response denied = _requireCompanyAdmin();

		if (denied != null) {
			return denied;
		}

		Map<String, String> snapshot = MorphixReadiness.snapshot();

		JSONObject json = JSONFactoryUtil.createJSONObject();

		for (Map.Entry<String, String> entry : snapshot.entrySet()) {
			json.put(entry.getKey(), entry.getValue());
		}

		return _ok(json.toString());
	}

	/**
	 * GET /v1.0/jobs — every persisted Morphix job (up to {@code
	 * MorphixJobStore.MAX_JOBS}), same shape as the Execute polling
	 * endpoint.
	 */
	@GET
	@Path("/v1.0/jobs")
	@Produces(MediaType.APPLICATION_JSON)
	public Response jobs() {
		Response denied = _requireCompanyAdmin();

		if (denied != null) {
			return denied;
		}

		return _ok(MorphixJobStore.toStatusJSON().toString());
	}

	/**
	 * GET /v1.0/jobs/{jobId} — one job's full status, including
	 * quarantine and migrated-entry counts. 404 if unknown.
	 */
	@GET
	@Path("/v1.0/jobs/{jobId}")
	@Produces(MediaType.APPLICATION_JSON)
	public Response job(@PathParam("jobId") String jobId) {
		Response denied = _requireCompanyAdmin();

		if (denied != null) {
			return denied;
		}

		MorphixJob job = MorphixJobStore.get(jobId);

		if (job == null) {
			return _error(
				Response.Status.NOT_FOUND.getStatusCode(),
				"No Morphix job found for id " + jobId);
		}

		return _ok(_jobJSON(job).toString());
	}

	/**
	 * POST /v1.0/jobs/{jobId}/rollback — deletes every Object entry the
	 * job created (never touches Service Builder tables). See {@link
	 * RollbackService}.
	 */
	@POST
	@Path("/v1.0/jobs/{jobId}/rollback")
	@Produces(MediaType.APPLICATION_JSON)
	public Response rollbackJob(@PathParam("jobId") String jobId) {
		Response denied = _requireCompanyAdmin();

		if (denied != null) {
			return denied;
		}

		try {
			RollbackReport report = _rollbackService.rollback(
				jobId, AdminGuard.getUserId());

			return _ok(report.toJSONObject().toString());
		}
		catch (IllegalArgumentException illegalArgumentException) {
			return _error(
				Response.Status.NOT_FOUND.getStatusCode(),
				illegalArgumentException.getMessage());
		}
		catch (Exception exception) {
			_log.error("Rollback failed for job " + jobId, exception);

			return _error(
				Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(),
				exception.getMessage());
		}
	}

	/**
	 * GET /v1.0/ci/dry-run-report — honest MVP stub: this REST layer has
	 * no portlet session to read a "last plan" from, so this always
	 * returns 404. Use the POST variant with a service.xml payload
	 * instead.
	 */
	@GET
	@Path("/v1.0/ci/dry-run-report")
	@Produces(MediaType.APPLICATION_JSON)
	public Response dryRunReport() {
		Response denied = _requireCompanyAdmin();

		if (denied != null) {
			return denied;
		}

		return _error(
			Response.Status.NOT_FOUND.getStatusCode(),
			"No server-side plan available over REST. POST a service.xml " +
				"payload to this same path instead: " +
					"{\"serviceXml\": \"<contents>\"}");
	}

	/**
	 * POST /v1.0/ci/dry-run-report — body: {@code {"serviceXml": "..."}}.
	 * Parses the service.xml, builds a plan, runs a dry-run, and returns
	 * the same JSON as the Analyze "Download JSON" button. HTTP 200 if no
	 * field is BLOCKED, HTTP 422 otherwise — safe to use as a CI gate.
	 */
	@POST
	@Path("/v1.0/ci/dry-run-report")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response dryRunReport(String body) {
		Response denied = _requireCompanyAdmin();

		if (denied != null) {
			return denied;
		}

		if (Validator.isNull(body)) {
			return _error(
				Response.Status.BAD_REQUEST.getStatusCode(),
				"Request body must be JSON: {\"serviceXml\": \"...\"}");
		}

		try {
			JSONObject requestJson = JSONFactoryUtil.createJSONObject(body);

			String serviceXml = requestJson.getString("serviceXml");

			if (Validator.isNull(serviceXml)) {
				return _error(
					Response.Status.BAD_REQUEST.getStatusCode(),
					"Missing required \"serviceXml\" field");
			}

			ServiceXmlDiscovery discovery = ServiceXmlParser.parse(
				"service.xml",
				serviceXml.getBytes(StandardCharsets.UTF_8));

			MigrationPlan plan = AnalyzeService.buildPlan(discovery);

			DryRunReport dryRunReport = new DryRunReport(plan);

			boolean hasBlocked = false;

			for (EntityMigrationPlan entityPlan : plan.getEntityPlans()) {
				if (entityPlan.blockedCount() > 0) {
					hasBlocked = true;

					break;
				}
			}

			int status = hasBlocked ?
				422 : Response.Status.OK.getStatusCode();

			return Response.status(
				status
			).entity(
				dryRunReport.toJson()
			).type(
				MediaType.APPLICATION_JSON
			).build();
		}
		catch (Exception exception) {
			_log.debug("Unable to build CI dry-run report", exception);

			return _error(
				Response.Status.BAD_REQUEST.getStatusCode(),
				"Unable to parse service.xml: " + exception.getMessage());
		}
	}

	private JSONObject _jobJSON(MorphixJob job) {
		JSONObject json = JSONFactoryUtil.createJSONObject();

		json.put("jobId", job.getJobId());
		json.put("action", job.getAction());
		json.put("namespace", job.getNamespace());
		json.put("status", job.getStatus().name());
		json.put("completed", job.getCompletedCount());
		json.put("failed", job.getFailedCount());
		json.put("pending", job.getPendingCount());
		json.put("quarantine", job.getQuarantine().size());
		json.put("migrated", job.getMigratedEntries().size());
		json.put(
			"errorMessage",
			(job.getErrorMessage() != null) ? job.getErrorMessage() : "");
		json.put(
			"startedAt",
			(job.getStartedAt() != null) ?
				job.getStartedAt().toEpochMilli() : 0);
		json.put(
			"finishedAt",
			(job.getFinishedAt() != null) ?
				job.getFinishedAt().toEpochMilli() : 0);
		json.put("terminal", job.isTerminal());

		return json;
	}

	/**
	 * @return {@code null} when the caller is a company admin / omniadmin,
	 * or a 403 {@link Response} to return immediately otherwise.
	 */
	private Response _requireCompanyAdmin() {
		try {
			AdminGuard.requireCompanyAdmin();

			return null;
		}
		catch (PrincipalException principalException) {
			return _error(
				Response.Status.FORBIDDEN.getStatusCode(),
				"Company administrator or omniadmin role is required");
		}
	}

	private Response _ok(String jsonBody) {
		return Response.ok(
			jsonBody
		).type(
			MediaType.APPLICATION_JSON
		).build();
	}

	private Response _error(int statusCode, String message) {
		JSONObject json = JSONFactoryUtil.createJSONObject();

		json.put("error", (message != null) ? message : "");

		return Response.status(
			statusCode
		).entity(
			json.toString()
		).type(
			MediaType.APPLICATION_JSON
		).build();
	}

	@Reference
	private RollbackService _rollbackService;

	private static final Log _log = LogFactoryUtil.getLog(
		MorphixRestResource.class);

}
