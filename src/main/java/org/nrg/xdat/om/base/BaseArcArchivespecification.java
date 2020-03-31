/*
 * xnat-data-models: org.nrg.xdat.om.base.BaseArcArchivespecification
 * XNAT http://www.xnat.org
 * Copyright (c) 2019, Washington University School of Medicine
 * All Rights Reserved
 *
 * Released under the Simplified BSD.
 */

package org.nrg.xdat.om.base;

import com.google.common.base.Predicate;
import com.google.common.collect.Iterables;
import java.nio.file.Paths;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.nrg.xdat.XDAT;
import org.nrg.xdat.base.BaseElement;
import org.nrg.xdat.model.ArcProjectI;
import org.nrg.xdat.om.ArcPathinfo;
import org.nrg.xdat.om.ArcProject;
import org.nrg.xdat.om.base.auto.AutoArcArchivespecification;
import org.nrg.xdat.security.helpers.Users;
import org.nrg.xdat.security.user.exceptions.UserInitException;
import org.nrg.xdat.security.user.exceptions.UserNotFoundException;
import org.nrg.xft.ItemI;
import org.nrg.xft.exception.ElementNotFoundException;
import org.nrg.xft.exception.FieldNotFoundException;
import org.nrg.xft.exception.XFTInitException;
import org.nrg.xft.security.UserI;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author XDAT
 */
@Slf4j
@SuppressWarnings("unused")
public abstract class BaseArcArchivespecification extends AutoArcArchivespecification {
    public BaseArcArchivespecification(final ItemI item) {
        super(item);
        log.debug("Initializing arc spec with item of type {}", item.getXSIType());
    }

    public BaseArcArchivespecification(final UserI user) {
        super(user);
        log.debug("Initializing arc spec for user {}", user.getUsername());
    }

    /*
     * @deprecated Use BaseArcArchivespecification(UserI user)
     **/
    public BaseArcArchivespecification() {
        log.debug("Initializing arc spec with default constructor");
    }

    public BaseArcArchivespecification(final Hashtable properties, final UserI user) {
        super(properties, user);
        log.debug("Initializing arc spec for user {} and properties: {}", user.getUsername(), properties);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public <A extends ArcProjectI> List<A> getProjects_project() {
        //noinspection unchecked
        return (List<A>) new ArrayList<>(getArcProjects().values());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void setProjects_project(final ItemI item) throws Exception {
        log.debug("Setting the arc projects from an item of type {}", item.getXSIType());
        _projects.clear();
        super.setProjects_project(item);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void removeProjects_project(final int index) throws java.lang.IndexOutOfBoundsException {
        log.debug("Removing the arc project at index {}", index);
        _projects.clear();
        super.removeProjects_project(index);
    }

    public String getGlobalArchivePath() {
        return getGlobalPath("archivePath");
    }

    public String getGlobalPrearchivePath() {
        return getGlobalPath("prearchivePath");
    }

    public String getGlobalCachePath() {
        return getGlobalPath("cachePath");
    }

    public String getGlobalBuildPath() {
        return getGlobalPath("buildPath");
    }

    public String getArchivePathForProject(final String id) {
        return getProjectPath(getProjectArc(id), "archivePath");
    }

    public String getCachePathForProject(final String id) {
        return getProjectPath(getProjectArc(id), "cachePath");
    }

    public Integer getPrearchiveCodeForProject(final String id) {
        final ArcProject project = getProjectArc(id);
        if (project == null) {
            log.warn("Got request for prearchive code for project {}, but couldn't find the arc project for that ID", id);
            return null;
        }

        final Integer prearchiveCode = project.getPrearchiveCode();
        log.debug("Got request for prearchive code for arc project {}, returning value \"{}\"", project.getId(), prearchiveCode);
        return prearchiveCode;
    }

    public Integer getAutoQuarantineCodeForProject(final String id) {
        final ArcProject project = getProjectArc(id);
        if (project == null) {
            log.warn("Got request for prearchive code for project {}, but couldn't find the arc project for that ID", id);
            return null;
        }

        final Integer quarantineCode = project.getQuarantineCode();
        log.debug("Got request for quarantine code for arc project {}, returning value \"{}\"", project.getId(), quarantineCode);
        return quarantineCode;
    }

    public String getPrearchivePathForProject(final String id) {
        return getProjectPath(getProjectArc(id), "prearchivePath");
    }

    public String getBuildPathForProject(final String id) {
        return getProjectPath(getProjectArc(id), "buildPath");
    }

    public ArcProject getProjectArc(final String id) {
        final ArcProject project = (ArcProject) getArcProjects().get(id);
        log.debug("Got request for ArcProject with ID {}, {}", id, project != null ? "found it" : "didn't find it");
        return project;
    }

    public boolean isComplete() {
        return getGlobalpaths() != null && !StringUtils.isAnyBlank(getSiteId(), getSiteAdminEmail(), getGlobalpaths().getArchivepath(), getGlobalpaths().getPrearchivepath(), getGlobalpaths().getCachepath(), getGlobalpaths().getBuildpath(), getGlobalpaths().getFtppath());
    }

    private NamedParameterJdbcTemplate getTemplate() {
        if (_template == null) {
            _template = XDAT.getNamedParameterJdbcTemplate();
        }
        return _template;
    }

    private Map<String, ArcProjectI> getArcProjects() {
        log.trace("Got request for list of arc projects");
        if (!_projects.isEmpty()) {
            final StaleArcProjectPredicate isStaleInstance = new StaleArcProjectPredicate(getTemplate());
            final Iterator<ArcProjectI>    staleInstances  = Iterables.filter(_projects.values(), isStaleInstance).iterator();
            if (staleInstances.hasNext()) {
                log.info("Found {} projects, but at least one of them is stale (i.e. cached modified date is out of sync with persisted modified date), refreshing", _projects.size());
                final Map<String, ArcProjectI> updated = new HashMap<>();
                final List<String>             removed = new ArrayList<>();
                while (staleInstances.hasNext()) {
                    final ArcProjectI arcProject   = staleInstances.next();
                    if (arcProject != null) {
                        final String arcProjectId = arcProject.getId();
                        if (StringUtils.isNotBlank(arcProjectId)) {
                            if (!arcProjectExists(arcProjectId)) {
                                removed.add(arcProjectId);
                            } else {
                                final UserI user = getUserWithFallback();
                                final ArcProject retrieved = ArcProject.getArcProjectsByArcProjectId(arcProjectId, user, false);
                                if (retrieved != null) {
                                    updated.put(arcProjectId, retrieved);
                                } else {
                                    if (user != null) {
                                        log.error("The arc project with ID {} seems to exist (I looked up its ID in the database) but when I tried to retrieve it as user {} I got null. Adding it to removed projects, but this is weird.", arcProjectId, user.getUsername());
                                    } else {
                                        log.error("The arc project with ID {} seems to exist (I looked up its ID in the database) but when I tried to retrieve it with a null user I got null. Adding it to removed projects, but this is weird.", arcProjectId);
                                    }
                                    removed.add(arcProjectId);
                                }
                            }
                        } else {
                            log.warn("I got a non-null instance in a list of stale arc projects but the arc-project ID is blank. I'm ignoring it for now but this could indicate an issue with project and/or arc project configuration: {}", arcProject);
                        }
                    } else {
                        log.warn("I got a null instance in a list of stale arc projects. I'm ignoring it for now but this could indicate an issue with project and/or arc project configuration.");
                    }
                }
                for (final String removedId : removed) {
                    _projects.remove(removedId);
                }
                _projects.putAll(updated);
            }
        }
        if (_projects.isEmpty()) {
            try {
                log.debug("No cached arc projects found, initializing");
                // Call BaseElement.WrapItems() here because the super.getProjects_project() calls that, but it's
                // difficult to force it to clear its cached list of ArcProject objects.
                for (final Object object : BaseElement.WrapItems(getChildItems("projects/project"))) {
                    final ArcProject project = (ArcProject) object;
                    log.trace("Added arc project for project {} to cache", project.getId());
                    _projects.put(project.getId(), project);
                }
            } catch (XFTInitException | ElementNotFoundException | FieldNotFoundException e) {
                log.error("An error occurred trying to retrieve the list of arc projects", e);
                return Collections.emptyMap();
            }
        }

        log.debug("Returning {} cached arc projects", _projects.size());
        return _projects;
    }

    private UserI getUserWithFallback() {
        final UserI user = getUser();
        if (user != null) {
            return user;
        }
        final UserI insertUser = getInsertUser();
        if (insertUser != null) {
            log.info("The primary user for the arc-spec instance is null, tried insert user, which is not null: {}", insertUser.getUsername());
            return insertUser;
        }
        final UserI adminUser = Users.getAdminUser();
        if (adminUser != null) {
            log.info("The primary and insert users for the arc-spec instance are null, tried admin user, which is not null: {}", adminUser.getUsername());
            return adminUser;
        }
        final SecurityContext context = SecurityContextHolder.getContext();
        if (context != null) {
            final Authentication authentication = context.getAuthentication();
            if (authentication != null) {
                final Object principal = authentication.getPrincipal();
                if (principal != null) {
                    if (principal instanceof UserI) {
                        log.warn("The primary and insert users for the arc-spec instance are null, as is the primary admin user (through Users.getAdminUser()), which is also null. Found user in security context: {}", ((UserI) principal).getUsername());
                        return (UserI) principal;
                    } else if (principal instanceof String) {
                        log.warn("The primary and insert users for the arc-spec instance are null, as is the primary admin user (through Users.getAdminUser()), which is also null. Found a principal as a string in security context, will try to retrieve that: {}", principal);
                        try {
                            final UserI retrieved = Users.getUser((String) principal);
                            if (retrieved != null) {
                                log.info("Retrieved user: {}", retrieved.getUsername());
                                return retrieved;
                            }
                        } catch (UserInitException | UserNotFoundException e) {
                            log.error("Tried to retrieve user, but got an error: {}", principal, e);
                        }
                    }
                    log.warn("The primary and insert users for the arc-spec instance are null, as is the primary admin user (through Users.getAdminUser()), which is also null. Returning null.");
                    return null;
                } else {
                    log.warn("The primary and insert users for the arc-spec instance are null, as is the primary admin user (through Users.getAdminUser()), which is also null. Tried to retrieve user from security context, but the authentication object has no principal object. Returning null.");
                }
            } else {
                log.warn("The primary and insert users for the arc-spec instance are null, as is the primary admin user (through Users.getAdminUser()), which is also null. Tried to retrieve user from security context, but the security context has no authentication object. Returning null.");
            }
        } else {
            log.warn("The primary and insert users for the arc-spec instance are null, as is the primary admin user (through Users.getAdminUser()), which is also null. Tried to retrieve user from security context, but there is no security context. Returning null.");
        }
        return null;
    }

    private String getProjectPath(final ArcProject project, final String path) {
        final String rawPath  = getRawPathForProject(project, path);
        final String resolved = StringUtils.isNotBlank(rawPath) ? StringUtils.appendIfMissing(StringUtils.replaceChars(rawPath, '\\', '/'), "/") : null;
        log.debug("Got request for path \"{}\" from arc project {}, returning value \"{}\"", path, project.getId(), resolved);
        return resolved;
    }

    private String getGlobalPath(final String path) {
        final String rawPath  = getRawGlobalPath(path);
        final String resolved = StringUtils.isNotBlank(rawPath) ? StringUtils.appendIfMissing(StringUtils.replaceChars(rawPath, '\\', '/'), "/") : null;
        log.debug("Got request for global path \"{}\", returning value \"{}\"", path, resolved);
        return resolved;
    }

    private String getRawPathForProject(final ArcProject project, final String path) {
        if (project == null) {
            log.warn("Got request for path \"{}\" from an arc project but the submitted project is null", path);
            return null;
        }
        final String projectPath = getPathInfoProperty(project.getPaths(), path);
        if (StringUtils.isNotBlank(projectPath)) {
            log.debug("Got request for path \"{}\" from arc project {}, returning value \"{}\"", path, project.getId(), projectPath);
            return projectPath;
        }
        final String globalPath = getRawGlobalPath(project, path);
        log.debug("Got request for path \"{}\" from arc project {}, but that wasn't set for the project. Returning global value for this path: \"{}\"", path, project.getId(), globalPath);
        return globalPath;
    }

    private String getRawGlobalPath(final String path) {
        return getRawGlobalPath(null, path);
    }

    private String getRawGlobalPath(final @Nullable ArcProject project, final String path) {
        final String resolved = StringUtils.defaultIfBlank(getPathInfoProperty(getGlobalpaths(), path), ".");
        return project != null ? Paths.get(resolved, project.getId()).toString() : resolved;
    }

    private boolean arcProjectExists(final String arcProjectId) {
        return _template.queryForObject(QUERY_ARC_PROJECT_EXISTS, new MapSqlParameterSource("id", arcProjectId), Boolean.class);
    }

    private static String getPathInfoProperty(final ArcPathinfo pathInfo, final String path) {
        if (pathInfo == null || StringUtils.isBlank(path)) {
            return null;
        }
        try {
            return pathInfo.getStringProperty(path);
        } catch (ElementNotFoundException | FieldNotFoundException e) {
            logger.error(e);
            return null;
        }
    }

    private static class StaleArcProjectPredicate implements Predicate<ArcProjectI> {
        StaleArcProjectPredicate(final NamedParameterJdbcTemplate template) {
            _projectDates = template.query(QUERY_ARC_PROJECT_LAST_MODIFIED, ARC_PROJECT_LAST_MODIFIED);
        }

        @Override
        public boolean apply(@Nullable final ArcProjectI arcProject) {
            if (arcProject == null) {
                log.warn("Found a null arc-project instance while trying to filter stale instances. I can't tell you much more because it's null.");
                return false;
            }
            final String arcProjectId = arcProject.getId();
            if (!_projectDates.containsKey(arcProjectId)) {
                return true;
            }
            final Timestamp timestamp = _projectDates.get(arcProjectId);
            return timestamp == null || timestamp.getTime() > ((ArcProject) arcProject).getItem().getLastModified().getTime();
        }

        private final Map<String, Timestamp> _projectDates;
    }

    private static final String QUERY_ARC_PROJECT_EXISTS        = "SELECT EXISTS(SELECT TRUE FROM arc_project WHERE id = :id) AS exists";
    private static final String QUERY_ARC_PROJECT_LAST_MODIFIED = "SELECT "
                                                                  + "    p.id, "
                                                                  + "    m.last_modified "
                                                                  + "FROM "
                                                                  + "    arc_project p "
                                                                  + "    LEFT JOIN arc_project_meta_data m ON p.project_info = m.meta_data_id";

    private static final ResultSetExtractor<Map<String, Timestamp>> ARC_PROJECT_LAST_MODIFIED = new ResultSetExtractor<Map<String, Timestamp>>() {
        @Override
        public Map<String, Timestamp> extractData(final ResultSet results) throws SQLException, DataAccessException {
            final Map<String, Timestamp> dates = new HashMap<>();
            while (results.next()) {
                dates.put(results.getString("id"), results.getTimestamp("last_modified"));
            }
            return dates;
        }
    };

    private final Map<String, ArcProjectI>   _projects = new HashMap<>();
    private       NamedParameterJdbcTemplate _template;
}
