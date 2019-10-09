/*
 * xnat-data-models: org.nrg.xdat.om.base.BaseWrkWorkflowdata
 * XNAT http://www.xnat.org
 * Copyright (c) 2017, Washington University School of Medicine
 * All Rights Reserved
 *
 * Released under the Simplified BSD.
 */
package org.nrg.xdat.om.base;

import org.nrg.pipeline.XnatPipelineLauncher;
import org.nrg.xdat.XDAT;
import org.nrg.xdat.model.WrkAbstractexecutionenvironmentI;
import org.nrg.xdat.om.WrkWorkflowdata;
import org.nrg.xdat.om.WrkXnatexecutionenvironment;
import org.nrg.xdat.om.base.auto.AutoWrkWorkflowdata;
import org.nrg.xft.ItemI;
import org.nrg.xft.XFTItem;
import org.nrg.xft.db.PoolDBUtils;
import org.nrg.xft.event.EventMetaI;
import org.nrg.xft.event.EventUtils.CATEGORY;
import org.nrg.xft.event.EventUtils.TYPE;
import org.nrg.xft.event.entities.WorkflowStatusEvent;
import org.nrg.xft.event.persist.PersistentWorkflowI;
import org.nrg.xft.exception.ElementNotFoundException;
import org.nrg.xft.exception.XFTInitException;
import org.nrg.xft.schema.Wrappers.GenericWrapper.GenericWrapperElement;
import org.nrg.xft.search.CriteriaCollection;
import org.nrg.xft.security.UserI;
import org.nrg.xft.utils.FileUtils;

import java.io.File;
import java.io.Serializable;
import java.util.*;

/**
 * @author XDAT
 *
 */
@SuppressWarnings({"unchecked","rawtypes"})
public class BaseWrkWorkflowdata extends AutoWrkWorkflowdata implements PersistentWorkflowI{

    public static final String AWAITING_ACTION = "AWAITING ACTION";
    public static final String FAILED = "FAILED";
    public static final String RUNNING = "RUNNING";
    public static final String COMPLETE = "COMPLETE";
    public static final String ERROR = "ERROR";
    public static final String QUEUED = "QUEUED";
    public static final String FAILED_DISMISSED = "FAILED (DISMISSED)";

	public BaseWrkWorkflowdata(ItemI item)
	{
		super(item);
	}

	public BaseWrkWorkflowdata(UserI user)
	{
		super(user);
	}

	/*
	 * @deprecated Use BaseWrkWorkflowdata(UserI user)
	 **/
	public BaseWrkWorkflowdata()
	{}

	public BaseWrkWorkflowdata(Hashtable properties, UserI user)
	{
		super(properties,user);
	}


    public boolean isActive(){
        return !(isComplete() || isFailed() || this.getStatus().equalsIgnoreCase(FAILED_DISMISSED));
    }

    public boolean isComplete() {
        return this.getStatus().equalsIgnoreCase(COMPLETE);
    }

    public boolean isFailed() {
        return this.getStatus().equalsIgnoreCase(ERROR) ||
                (this.getStatus().toUpperCase().startsWith(FAILED) && !this.getStatus().equalsIgnoreCase(FAILED_DISMISSED));
    }

    public static ArrayList getWrkWorkflowdatasByField(org.nrg.xft.search.CriteriaCollection criteria, org.nrg.xft.security.UserI user,boolean preLoad, String sortField, String sortOrder)
    {
        final ArrayList al = new ArrayList();
        try {
            org.nrg.xft.collections.ItemCollection items = org.nrg.xft.search.ItemSearch.GetItems(criteria,user,preLoad);
            Iterator iter;
            if (sortField != null && sortOrder != null) {
                iter = items.getItems(sortField,sortOrder).iterator();
            }else {
                iter = items.getItemIterator();
            }
            while (iter.hasNext())
            {
                final WrkWorkflowdata vrc = new WrkWorkflowdata((XFTItem)iter.next());
                al.add(vrc);
            }
        } catch (Exception e) {
            logger.error("",e);
        }

        al.trimToSize();
        return al;
    }

    public String getOnlyPipelineName() {
        String rtn = getPipelineName();
        // prevent NPE
        if (rtn == null) {
        	return null;
        }
        if (rtn.endsWith(File.separator)) rtn = rtn.substring(0,rtn.length());
        int lastIndexOfSlash = rtn.lastIndexOf(File.separator);
        if (lastIndexOfSlash != -1) {
            rtn = rtn.substring(lastIndexOfSlash + 1);
        }else {
           lastIndexOfSlash = rtn.lastIndexOf("/");
           if (lastIndexOfSlash != -1) 
               rtn = rtn.substring(lastIndexOfSlash + 1);
        }
        int lastIndexOfDot = rtn.lastIndexOf(".");
        if (lastIndexOfDot != -1 ) {
            rtn = rtn.substring(0,lastIndexOfDot);
        }
        return rtn;
    }


    /**
     * Constructs the XnatPipelineLauncher object for the most recent pipeline entry
     *
     * @param user The user who needs to relaunch the pipeline
     *
     * @return XnatPipelineLauncher to relaunch the pipeline or null if the pipeline is not waiting
     */
    public  XnatPipelineLauncher getLatestLauncherByStatus(UserI user) {
       XnatPipelineLauncher rtn = null;
       //Look for the latest workflow entry for this pipeline
       //If its status is matches then construct the workflow
       final String _status = getStatus();
       final WrkAbstractexecutionenvironmentI absExecutionEnv = getExecutionenvironment();
       try {
           final WrkXnatexecutionenvironment xnatExecutionEnv = (WrkXnatexecutionenvironment)absExecutionEnv;
           rtn = xnatExecutionEnv.getLauncher(user);
           if (_status.equalsIgnoreCase(AWAITING_ACTION)) {
               rtn.setStartAt(getNextStepId());
           }
       }catch(ClassCastException cse) {

       }
        return rtn;

    }

    /**
     * Constructs the XnatPipelineLauncher object to be used to restart a FAILED pipeline
     *
     * @param user The user who needs to relaunch the pipeline
     *
     * @return XnatPipelineLauncher to relaunch the pipeline or null if the pipeline hasnt failed
     */
    public XnatPipelineLauncher restartWorkflow(UserI user) {
        return getLatestLauncherByStatus(user);
    }

    /**
     * Constructs the XnatPipelineLauncher object to be used to resume an awaiting pipeline
     *
     * @param user The user who needs to relaunch the pipeline
     *
     * @return XnatPipelineLauncher to relaunch the pipeline or null if the pipeline is not waiting
     */
    public XnatPipelineLauncher resumeWorkflow(UserI user) {
       return getLatestLauncherByStatus(user);
    }

    /**
     * Returns the most recent workflow status
     * @param id
     * @param data_type
     * @param external_id
     * @param user
     * @return
     */

    public static String GetLatestWorkFlowStatus(String id, String data_type, String external_id, UserI user) {
        final ArrayList wrkFlows = GetWorkFlowsOrderByLaunchTimeDesc(id,data_type,external_id,null, user);
        String rtn = "";
        if (wrkFlows != null && wrkFlows.size() > 0) {
            rtn = ((WrkWorkflowdata)wrkFlows.get(0)).getStatus();
        }
        return rtn;
    }

    /**
     * Returns the most recent workflow status for a pipeline
     * @param id
     * @param data_type
     * @param external_id
     * @param user
     * @return
     */

    public static String GetLatestWorkFlowStatus(String id, String data_type, String external_id,String pipelineName,org.nrg.xft.security.UserI user) {
        final ArrayList wrkFlows = GetWorkFlowsOrderByLaunchTimeDesc(id,data_type,external_id,pipelineName,user);
        String rtn = "";
        if (wrkFlows != null && wrkFlows.size() > 0) {
            rtn = ((WrkWorkflowdata)wrkFlows.get(0)).getStatus();
        }
        return rtn;
    }

    /**
     * Returns the most recent workflow status for a pipeline
     * @param id
     * @param data_type
     * @param external_id
     * @param user
     * @return
     */

    public static String GetLatestWorkFlowStatusByPipeline(String id, String data_type, String pipelineName, String external_id,org.nrg.xft.security.UserI user) {
        final ArrayList wrkFlows = GetWorkFlowsOrderByLaunchTimeDesc(id,data_type,external_id, pipelineName,user);
        String rtn = "";
        if (wrkFlows != null && wrkFlows.size() > 0) {
            rtn = ((WrkWorkflowdata)wrkFlows.get(0)).getStatus();
        }
        return rtn;
    }

    public static ArrayList GetWorkFlowsOrderByLaunchTimeDesc(String id, String dataType, String externalId, String pipelineName, org.nrg.xft.security.UserI user) {
        final ArrayList workflows = new ArrayList();
        org.nrg.xft.search.CriteriaCollection cc = new CriteriaCollection("AND");
        cc.addClause("wrk:workflowData.ID",id);
        cc.addClause("wrk:workflowData.data_type",dataType);
        if (externalId != null) cc.addClause("wrk:workflowData.ExternalID",externalId);
        if (pipelineName != null) cc.addClause("wrk:workflowData.pipeline_name",pipelineName);
        //Sort by Launch Time
        try {
            org.nrg.xft.collections.ItemCollection items = org.nrg.xft.search.ItemSearch.GetItems(cc,user,false);
            final ArrayList workitems = items.getItems("wrk:workflowData.launch_time","DESC");
            Iterator iter = workitems.iterator();
            while (iter.hasNext())
            {
                final WrkWorkflowdata vrc = new WrkWorkflowdata((XFTItem)iter.next());
                workflows.add(vrc);
            }
        }catch(Exception e) {
            logger.debug("",e);
        }
       logger.info("Workflows by Ordered by Launch Time " + workflows.size());
        return workflows;
    }
    
    public synchronized EventMetaI buildEvent(){
    	final Date d=Calendar.getInstance().getTime();
    	return new WorkflowEvent(null, d, this.getUser(), this.getEventId(), FileUtils.getTimestamp(d));
    }
    
    public class WorkflowEvent implements EventMetaI, Serializable {
        private static final long serialVersionUID = 42L;
    	final String message;
    	final Date d;
    	final UserI user;
    	final Number id;
    	final String timestamp;
    	
		public WorkflowEvent(String message, Date d, UserI user, Number id,
				String timestamp) {
			super();
			this.message = message;
			this.d = d;
			this.user = user;
			this.id = id;
			this.timestamp = timestamp;
		}

		@Override
		public String getMessage() {
			return message;
		}

		@Override
		public Date getEventDate() {
			return d;
		}

		@Override
		public String getTimestamp() {
			return timestamp;
		}

		@Override
		public UserI getUser() {
			return user;
		}

		@Override
		public Number getEventId() {
			return id;
		}
    	
    }

	public Number getEventId() {
		Number i= getWrkWorkflowdataId();
		if(i==null){
			try {
				i= getNextWorkflowID();
				setWrkWorkflowdataId(i.intValue());
			} catch (Exception e) {
				logger.error("",e);
			}
		}
		
		return i;
	}


    private static String __table=null;
    private static String __dbName=null;
    private static final String __pk="wrk_workflowData_id";
    private static String __sequence=null;
    private synchronized static Number getNextWorkflowID() throws Exception{
        if(__table==null){
        	try {
				GenericWrapperElement element=GenericWrapperElement.GetElement(WrkWorkflowdata.SCHEMA_ELEMENT_NAME);
				__dbName=element.getDbName();
				__table=element.getSQLName();
				__sequence=element.getSequenceName();
			} catch (XFTInitException e) {
				logger.error("",e);
			} catch (ElementNotFoundException e) {
				logger.error("",e);
			}
        }
    	return (Number)PoolDBUtils.GetNextID(__dbName, __table, __pk, __sequence);
    }

	@Override
	public Integer getWorkflowId() {
		return getWrkWorkflowdataId();
	}

	@Override
	public Date getLaunchTimeDate() {
		try {
			return getDateProperty("launch_time");
		} catch (Exception e) {
			logger.error("",e);
			return null;
		}
	}
    
	public String getUsername(){
		if(this.getInsertUser()!=null){
			return this.getInsertUser().getLogin();
		}else if(this.getUser()!=null){
			return this.getUser().getLogin();
		}else{
			return null;
		}
	}

	@Override
	public void setType(TYPE v) {
		this.setType(v.toString());
	}

	@Override
	public void setCategory(CATEGORY v) {
		this.setCategory(v.toString());
	}
	

	/*
	 * This method is called anytime a workflow entry is saved to the database.  
	 */
	@Override
	public void postSave() throws Exception {
		postSave(true);
	}
	
	@Override
	public void postSave(boolean triggerEvent) throws Exception {
		super.postSave();
		
		if(getStatus()!=null){			
			//status changed
			if(getWorkflowId()!=null && triggerEvent){
				XDAT.triggerEvent(WorkflowStatusEvent.class.getName() + getStatus(), new WorkflowStatusEvent(this));
			}
		}
	}
}
