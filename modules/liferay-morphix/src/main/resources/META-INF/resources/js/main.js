/**
 * Morphix — progressive enhancement (Liferay Control Panel)
 */
(function () {
	'use strict';

	var POLL_MS = 2500;

	function onReady(fn) {
		if (document.readyState !== 'loading') {
			fn();
		}
		else {
			document.addEventListener('DOMContentLoaded', fn);
		}
	}

	function statusLabelClass(status) {
		if (status === 'COMPLETED') {
			return 'label label-success';
		}

		if (status === 'FAILED') {
			return 'label label-danger';
		}

		if (status === 'RUNNING') {
			return 'label label-info';
		}

		if (status === 'PENDING') {
			return 'label label-warning';
		}

		return 'label label-secondary';
	}

	function updateJobsTable(payload) {
		var jobs = payload.jobs || [];

		jobs.forEach(function (job) {
			var row = document.querySelector(
				'[data-job-id="' + job.jobId + '"]'
			);

			if (!row) {
				return;
			}

			var statusEl = row.querySelector('[data-job-status]');
			var completedEl = row.querySelector('[data-job-completed]');
			var failedEl = row.querySelector('[data-job-failed]');
			var quarantineEl = row.querySelector('[data-job-quarantine]');

			if (statusEl) {
				statusEl.className = statusLabelClass(job.status);
				statusEl.innerHTML =
					'<span class="label-item label-item-expand">' +
					job.status +
					'</span>';
			}

			if (completedEl) {
				completedEl.textContent = job.completed;
			}

			if (failedEl) {
				failedEl.textContent = job.failed;
				failedEl.className = job.failed > 0 ? 'text-danger' : '';
			}

			if (quarantineEl) {
				quarantineEl.textContent = job.quarantine;
				quarantineEl.className =
					job.quarantine > 0 ? 'text-warning' : '';
			}
		});
	}

	function startJobPoll() {
		var config = document.querySelector('[data-morphix-poll="true"]');

		if (!config) {
			return;
		}

		var url = config.getAttribute('data-morphix-poll-url');

		if (!url) {
			return;
		}

		var timer = setInterval(function () {
			fetch(url, {
				credentials: 'same-origin',
				headers: {
					Accept: 'application/json'
				}
			})
				.then(function (response) {
					if (!response.ok) {
						throw new Error('jobStatus ' + response.status);
					}

					return response.json();
				})
				.then(function (payload) {
					updateJobsTable(payload);

					if (!payload.hasOpenJobs) {
						clearInterval(timer);

						var reloadUrl = config.getAttribute(
							'data-morphix-reload-url'
						);

						if (reloadUrl) {
							window.location.href = reloadUrl;
						}
						else {
							window.location.reload();
						}
					}
				})
				.catch(function () {
					// Keep polling; transient CP errors are common.
				});
		}, POLL_MS);
	}

	function bindFilePickers(root) {
		var inputs = root.querySelectorAll('[data-morphix-file-input]');

		inputs.forEach(function (input) {
			var nameEl =
				input.parentElement &&
				input.parentElement.querySelector('[data-morphix-file-name]');

			if (!nameEl) {
				return;
			}

			var emptyLabel = nameEl.textContent;

			input.addEventListener('change', function () {
				if (input.files && input.files.length > 0) {
					nameEl.textContent = input.files[0].name;
					nameEl.classList.add('is-selected');
				}
				else {
					nameEl.textContent = emptyLabel;
					nameEl.classList.remove('is-selected');
				}
			});
		});
	}

	onReady(function () {
		var root =
			document.querySelector('.morphix-app') ||
			document.querySelector('.liferay-morphix-portlet');

		if (root) {
			root.setAttribute('data-morphix-ready', 'true');
			bindFilePickers(root);
		}

		startJobPoll();
	});
})();
