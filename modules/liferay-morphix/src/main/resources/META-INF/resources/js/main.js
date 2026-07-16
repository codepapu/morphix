/**
 * Morphix — progressive enhancement (Liferay Control Panel)
 */
(function () {
	'use strict';

	function onReady(fn) {
		if (document.readyState !== 'loading') {
			fn();
		}
		else {
			document.addEventListener('DOMContentLoaded', fn);
		}
	}

	onReady(function () {
		var root = document.querySelector('.liferay-morphix-portlet');

		if (!root) {
			return;
		}

		root.setAttribute('data-morphix-ready', 'true');
	});
})();
