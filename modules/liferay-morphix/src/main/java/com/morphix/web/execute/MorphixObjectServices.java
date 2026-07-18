package com.morphix.web.execute;

import com.liferay.object.service.ObjectDefinitionLocalService;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.component.annotations.ReferenceCardinality;
import org.osgi.service.component.annotations.ReferencePolicy;
import org.osgi.service.component.annotations.ReferencePolicyOption;

/**
 * Checks whether the Liferay Objects API is available at runtime.
 * Activates only when ObjectDefinitionLocalService is resolvable.
 */
@Component(immediate = true, service = MorphixObjectServices.class)
public class MorphixObjectServices {

	public static boolean isObjectsAvailable() {
		return _available;
	}

	@Reference(
		cardinality = ReferenceCardinality.OPTIONAL,
		policy = ReferencePolicy.DYNAMIC,
		policyOption = ReferencePolicyOption.GREEDY
	)
	protected void setObjectDefinitionLocalService(
		ObjectDefinitionLocalService objectDefinitionLocalService) {

		_available = (objectDefinitionLocalService != null);
	}

	protected void unsetObjectDefinitionLocalService(
		ObjectDefinitionLocalService objectDefinitionLocalService) {

		_available = false;
	}

	private static volatile boolean _available;

}
