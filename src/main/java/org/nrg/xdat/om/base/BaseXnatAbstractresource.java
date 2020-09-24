/*
 * xnat-data-models: org.nrg.xdat.om.base.BaseXnatAbstractresource
 * XNAT http://www.xnat.org
 * Copyright (c) 2017, Washington University School of Medicine
 * All Rights Reserved
 *
 * Released under the Simplified BSD.
 */
package org.nrg.xdat.om.base;

import org.nrg.xdat.model.CatEntryI;
import org.nrg.xdat.model.XnatAbstractresourceTagI;
import org.nrg.xdat.om.base.auto.AutoXnatAbstractresource;
import org.nrg.xft.ItemI;
import org.nrg.xft.event.EventMetaI;
import org.nrg.xft.security.UserI;
import org.nrg.xft.utils.FileUtils;
import org.nrg.xnat.utils.CatalogUtils;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.Map;

/**
 * @author XDAT
 *
 */
@SuppressWarnings({"rawtypes", "unused"})
public abstract class BaseXnatAbstractresource extends AutoXnatAbstractresource {

	public BaseXnatAbstractresource(ItemI item)
	{
		super(item);
	}

	public BaseXnatAbstractresource(UserI user)
	{
		super(user);
	}

	/*
	 * @deprecated Use BaseXnatAbstractresource(UserI user)
	 **/
	public BaseXnatAbstractresource()
	{}

	public BaseXnatAbstractresource(Hashtable properties, UserI user)
	{
		super(properties,user);
	}

    /**
     * Returns ArrayList of java.io.File objects
     * @return The corresponding files.
     */
    public abstract ArrayList<File> getCorrespondingFiles(String rootPath);

    /**
     * Returns Map of java.io.File objects to Catalog Entries within rootPath
     * @return The map
     */
    public abstract Map<File, CatEntryI> getCorrespondingFilesWithCatEntries(String rootPath);


    /**
     * Returns ArrayList of java.lang.String objects
     * @return The corresponding file names.
     */
    public abstract ArrayList getCorrespondingFileNames(String rootPath);


    Long size = null;
    public long getSize(String rootPath){
        if (size ==null){
            calculate(rootPath);
        }
        return size;
    }
    
    public String getReadableFileStats() {
        return CatalogUtils.formatFileStats(getLabel(), getFileCount(), getFileSize());
    }

    public String getReadableFileSize() {
        Object fileSize = getFileSize();
        if (fileSize == null) {
            return "Empty";
        }
        return CatalogUtils.formatSize((Long) fileSize);
    }

    public void calculate(String rootPath){
    	long sizeI = 0;
        int countI = 0;
        for (File f : this.getCorrespondingFiles(rootPath)) {
            if (f.exists()){
                countI++;
                sizeI+=f.length();
            }
        }

        size = sizeI;
        count = countI;
    }

    Integer count = null;
    public Integer getCount(String rootPath){
        if (count ==null){
            calculate(rootPath);
        }
        return count;
    }

    /**
     * Prepends this path to the enclosed URI or path variables.
     * @param root    The root path to prepend.
     */
    public abstract void prependPathsWith(String root);

    /**
     * Relatives this path from the first occurrence of the indexOf string.
     * @param indexOf          The string from which to relativize.
     * @param caseSensitive    Whether the string should be matched exactly or not.
     */
    public abstract void relativizePaths(String indexOf, boolean caseSensitive);

    /**
     * Appends this path to the enclosed URI or path variables.
     */
    public abstract ArrayList<String> getUnresolvedPaths();

    public boolean isInRAWDirectory(){
        boolean hasRAW= false;
        for (String path : getUnresolvedPaths())
        {
            if (path.contains("RAW/"))
            {
                hasRAW=true;
                break;
            }
            if (path.contains("SCANS/"))
            {
                hasRAW=true;
                break;
            }
        }
        return hasRAW;
    }

    /**
     * Path to Files
     * @return The full path.
     */
    public String getFullPath(String rootPath){
        return "";
    }

    public String getContent(){
        return "";
    }

    public String getFormat(){
        return "";
    }

    /**
     * Deletes the folder for this resource catalog, saving a backup copy in the cache.
     *
     * @param rootPath The root path of the archive file system.
     * @param user     The user requesting the delete operation.
     * @param c        The event data
     *
     * @throws Exception When an error occurs.
     *
     * @deprecated Call {@link #deleteWithBackup(String, String, UserI, EventMetaI)} instead. This will be removed in future releases.
     */
    @Deprecated
    public void deleteWithBackup(final String rootPath, final UserI user, final EventMetaI c) throws Exception {
        deleteWithBackup(rootPath, null, user, c);
    }

    /**
     * Deletes the folder for this resource catalog, saving a backup copy in the cache.
     *
     * @param rootPath The root path of the archive file system.
     * @param project  The project that contains the abstract resource.
     * @param user     The user requesting the delete operation.
     * @param c        The event data
     *
     * @throws Exception When an error occurs.
     */
    public void deleteWithBackup(final String rootPath, final String project, final UserI user, final EventMetaI c) throws Exception{
    	deleteFromFileSystem(rootPath, project);
    }

    public void deleteFromFileSystem(String rootPath, String project){
        Map<File, CatEntryI> files = this.getCorrespondingFilesWithCatEntries(rootPath);
        for(File f : files.keySet()){
            try {
				FileUtils.MoveToCache(f);
				CatEntryI entry = files.get(f);
				if (entry != null) {
                    CatalogUtils.deleteFile(f, entry.getUri(), project);
                }
				if (FileUtils.CountFiles(f.getParentFile(),true) == 0) {
					FileUtils.DeleteFile(f.getParentFile());
				}
		    } catch (IOException e) {
		    	e.printStackTrace();
		    }
        }
    }
    
    public String getTagString(){
    	StringBuilder sb =new StringBuilder();
    	for(XnatAbstractresourceTagI tag:this.getTags_tag()){
    		if(sb.length()>0){
    			sb.append(",");
    		}
    		if(tag.getName()!=null){
    			sb.append(tag.getName()).append("=");
    		}
    		sb.append(tag.getTag());
    	}
    	
    	return sb.toString();
    }
    
    private String base_URI=null;
    public String getBaseURI(){return base_URI;}
    public void setBaseURI(String b){
    	if(b.startsWith("/REST") || b.startsWith("/data")){
    		this.base_URI=b;
    	}else{
    		this.base_URI="/data" +b;
    	}
    }
    
    
    public abstract void moveTo(File newSessionDir, String existingSessionDir, String rootPath,
                                @Nullable String currentProject, @Nullable String destinationProject,
                                UserI user, EventMetaI ci) throws Exception;
}
