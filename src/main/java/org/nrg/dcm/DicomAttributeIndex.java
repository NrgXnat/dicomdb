/**
 * Copyright (c) 2010 Washington University
 */
package org.nrg.dcm;

import org.dcm4che2.data.DicomElement;
import org.dcm4che2.data.DicomObject;

/**
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public interface DicomAttributeIndex {
	String getAttributeName(DicomObject o);

	/**
	 * Returns the name of the column for the target attribute in the SQL database.
	 * @return
	 */
	String getColumnName();
	
	/**
	 * Returns the tag path for this attribute index. Requires a context argument
	 * because private tags are relocatable.
	 * @return
	 */
	int[] getPath(DicomObject context);
	
	DicomElement getElement(DicomObject o);
	
	String getString(DicomObject o);
	String[] getStrings(DicomObject o);
	
	public static class Comparator implements java.util.Comparator<DicomAttributeIndex> {
		public int compare(final DicomAttributeIndex i0, final DicomAttributeIndex i1) {
			return i0.getColumnName().compareTo(i1.getColumnName());
		}
	}
}
