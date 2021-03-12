package org.nrg.xdat.shared;

import org.nrg.xdat.model.XnatAbstractresourceI;
import org.nrg.xdat.om.XnatAbstractresource;
import org.nrg.xdat.om.XnatResource;
import org.nrg.xdat.om.XnatResourceseries;
import org.nrg.xft.event.EventMetaI;
import org.nrg.xft.exception.InvalidValueException;
import org.nrg.xft.security.UserI;
import org.nrg.xft.utils.FileUtils;

import java.io.File;
import java.util.List;

public class OmUtils {
    private OmUtils() {
        // Nothing here.
    }

    public static void validateXnatAbstractResources(final String expectedPath, final List<XnatAbstractresourceI> resources) throws InvalidValueException {
        for (final XnatAbstractresourceI resource : resources) {
            final String uri;
            if (resource instanceof XnatResource) {
                uri = ((XnatResource) resource).getUri();
            } else if (resource instanceof XnatResourceseries) {
                uri = ((XnatResourceseries) resource).getPath();
            } else {
                continue;
            }
            FileUtils.ValidateUriAgainstRoot(uri, expectedPath, "URI references data outside of the project:" + uri);
        }
    }

    public static void deleteResourceFiles(final UserI user, final String rootPath, final String projectId, final List<XnatAbstractresourceI> resources, final EventMetaI event) throws Exception {
        deleteResourceFiles(user, rootPath, projectId, null, resources, event);
    }

    public static void deleteResourceFiles(final UserI user, final String rootPath, final String projectId, final File archivePath, final List<XnatAbstractresourceI> resources, final EventMetaI event) throws Exception {
        final String timestamp = FileUtils.getMsTimestamp();

        for (final XnatAbstractresourceI resource : resources) {
            ((XnatAbstractresource) resource).deleteWithBackup(rootPath, projectId, user, event, timestamp);
        }

        final File dir = archivePath != null ? archivePath : new File(rootPath);
        if (dir.exists()) {
            FileUtils.MoveToCache(dir, timestamp);
        }
    }
}
