/**
 * Copyright (c) 2007,2010 Washington University
 */
package org.nrg.dcm;

import org.nrg.attr.ReadableAttrDefSet;

/**
 * Describes a group of external attributes and their conversions from DICOM fields
 * @author Kevin A. Archie <karchie@wustl.edu>
 *
 */
public final class AttrDefSet extends org.nrg.attr.AttrDefSet<DicomAttributeIndex,String> {
	public AttrDefSet() {
		super(new DicomAttributeIndex.Comparator());
	}
	
	public AttrDefSet(ReadableAttrDefSet<DicomAttributeIndex,String> attrs) {
		super(new DicomAttributeIndex.Comparator(), attrs);
	}
	
	public void add(final String name, final int tag) {
		super.add(name, new FixedDicomAttributeIndex(tag));
	}
}
