<%--
/**
 * Morphix
 */
--%>

<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>

<%@ taglib uri="http://java.sun.com/portlet_2_0" prefix="portlet" %>

<%@ taglib uri="http://liferay.com/tld/aui" prefix="aui" %><%@
taglib uri="http://liferay.com/tld/clay" prefix="clay" %><%@
taglib uri="http://liferay.com/tld/frontend" prefix="liferay-frontend" %><%@
taglib uri="http://liferay.com/tld/theme" prefix="liferay-theme" %><%@
taglib uri="http://liferay.com/tld/ui" prefix="liferay-ui" %>

<%@ page import="com.morphix.web.analyze.AnalyzeService" %>
<%@ page import="com.morphix.web.analyze.DryRunReport" %>
<%@ page import="com.morphix.web.analyze.EntityMigrationPlan" %>
<%@ page import="com.morphix.web.analyze.FieldMapping" %>
<%@ page import="com.morphix.web.analyze.MigrationPlan" %>
<%@ page import="com.morphix.web.analyze.TypeMappingEngine" %>
<%@ page import="com.morphix.web.discover.ServiceXmlDiscovery" %>
<%@ page import="com.morphix.web.execute.MorphixJob" %>
<%@ page import="com.morphix.web.execute.MorphixJobStore" %>
<%@ page import="com.morphix.web.reconcile.ReconcileReport" %>
<%@ page import="com.morphix.web.util.MorphixAuditLog" %>
<%@ page import="com.morphix.web.util.MorphixObjectApiLinks" %>
<%@ page import="com.morphix.web.util.MorphixReadiness" %>
<%@ page import="com.morphix.web.util.MorphixSettings" %>
<%@ page import="com.morphix.web.util.MorphixWizard" %>

<%@ page import="com.morphix.web.display.context.MorphixDisplayContext" %>

<%@ page import="com.liferay.frontend.taglib.clay.servlet.taglib.util.NavigationItem" %>
<%@ page import="com.liferay.petra.string.StringPool" %>
<%@ page import="com.liferay.portal.kernel.language.LanguageUtil" %>
<%@ page import="com.liferay.portal.kernel.language.UnicodeLanguageUtil" %>
<%@ page import="com.liferay.portal.kernel.security.auth.AuthTokenUtil" %>
<%@ page import="com.liferay.portal.kernel.util.GetterUtil" %>
<%@ page import="com.liferay.portal.kernel.util.HtmlUtil" %>
<%@ page import="com.liferay.portal.kernel.util.ParamUtil" %>
<%@ page import="com.liferay.portal.kernel.util.Validator" %>

<%@ page import="java.text.SimpleDateFormat" %>
<%@ page import="java.util.Collections" %>
<%@ page import="java.util.Date" %>
<%@ page import="java.util.List" %>
<%@ page import="java.util.Map" %>

<liferay-frontend:defineObjects />

<liferay-theme:defineObjects />

<portlet:defineObjects />
