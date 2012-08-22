/**
 * Copyright (c) 2007,2010 Washington University
 */
package org.nrg.dcm;


/**
 * Describes a group of external attributes and their conversions from DICOM fields
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public final class MutableAttrDefs
extends org.nrg.attr.MutableAttrDefs<DicomAttributeIndex> implements AttrDefs {
	public MutableAttrDefs() {
		super(new DicomAttributeIndex.Comparator());
	}
	
	@SuppressWarnings("unchecked")
    public MutableAttrDefs(final AttrDefs attrs) {
		super(new DicomAttributeIndex.Comparator(), attrs);
	}
	
	public void add(final String name, final int tag) {
		super.add(name, new FixedDicomAttributeIndex(tag));
	}
}
