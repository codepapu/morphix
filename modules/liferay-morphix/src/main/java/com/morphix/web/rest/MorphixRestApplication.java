package com.morphix.web.rest;

import jakarta.ws.rs.core.Application;

import java.util.Collections;
import java.util.Set;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * Morphix v2.0: JAX-RS whiteboard application exposing the Morphix REST
 * API under {@code /o/morphix} — see {@link MorphixRestResource} for the
 * endpoints. Registered only when the JAX-RS whiteboard bundle
 * ({@code com.liferay.portal.remote.jaxrs.whiteboard}) is active; if it is
 * not, Morphix continues to work as a portlet-only app (this REST layer is
 * additive, not required).
 */
@Component(
	property = {
		"liferay.auth.verifier=true",
		"osgi.jaxrs.application.base=/morphix",
		"osgi.jaxrs.name=Morphix.REST"
	},
	service = Application.class
)
public class MorphixRestApplication extends Application {

	@Override
	public Set<Object> getSingletons() {
		return Collections.singleton(_morphixRestResource);
	}

	@Reference
	private MorphixRestResource _morphixRestResource;

}
